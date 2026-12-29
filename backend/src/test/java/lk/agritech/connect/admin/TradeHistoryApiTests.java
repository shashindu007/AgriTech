package lk.agritech.connect.admin;

import java.util.List;
import java.util.Map;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The history of an offer and its order for administrators (ATC-075): real tokens, the
 * whole security filter chain and a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class TradeHistoryApiTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private AuditLog audit;

	@Autowired
	private PlatformTransactionManager transactions;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private long listing;

	private long offer;

	@BeforeEach
	void createOffer() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		long plotId = this.farms.plot(this.farms.farm(this.farmer, "Test Farm"), "Test Field");
		int beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		long cycleId = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, beans);
		this.listing = this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 60, 20, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, cycleId, beans);
		this.offer = this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, status)
				values (?, ?, 150.50, 40, 6020, timestamptz '2099-01-31 18:29:59Z', 'ACCEPTED') returning id
				""", Long.class, this.listing, this.buyer);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from order_status_history");
		this.jdbc.update("delete from orders");
		this.jdbc.update("delete from offer_revisions");
		this.jdbc.update("delete from offers");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "DEALER", "OFFICER" })
	void onlyAdministratorsMayRead(String role) {
		assertThat(this.mvc.get().uri("/api/admin/offers/1/history").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(read("offers", this.offer, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(read("orders", 1, role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@ParameterizedTest
	@ValueSource(strings = { "offers", "orders" })
	void aNumberThatDoesNotExistIs404(String table) {
		assertThat(read(table, 999999999, "ADMIN")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void theOfferAndItsOrderAreOneHistoryTheOldestFirst() {
		long order = order();
		record(this.buyer, "OFFER_SENT", "offers", this.offer);
		record(this.farmer, "OFFER_ACCEPTED", "offers", this.offer);
		record(this.farmer, "ORDER_CREATED", "orders", order);
		record(null, "OFFER_ENDED", "offers", this.offer);

		for (MvcTestResult found : List.of(read("offers", this.offer, "ADMIN"), read("orders", order, "ADMIN"))) {
			assertThat(found).hasStatusOk();
			assertThat(found).bodyJson()
				.extractingPath("$.changes[*].action")
				.asArray()
				.containsExactly("OFFER_SENT", "OFFER_ACCEPTED", "ORDER_CREATED", "OFFER_ENDED");
			assertThat(found).bodyJson().extractingPath("$.offerId").isEqualTo((int) this.offer);
			assertThat(found).bodyJson().extractingPath("$.orderId").isEqualTo((int) order);
			assertThat(found).bodyJson().extractingPath("$.offerStatus").isEqualTo("ACCEPTED");
			assertThat(found).bodyJson().extractingPath("$.orderStatus").isEqualTo("OFFER_ACCEPTED");
			assertThat(found).bodyJson().extractingPath("$.listingId").isEqualTo((int) this.listing);
			assertThat(found).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
			assertThat(found).bodyJson().extractingPath("$.farmer.id").isEqualTo((int) this.farmer);
			assertThat(found).bodyJson().extractingPath("$.buyer.id").isEqualTo((int) this.buyer);
			assertThat(found).bodyJson().extractingPath("$.changes[0].actorName").isEqualTo("Test Farmer 2");
			assertThat(found).bodyJson().extractingPath("$.changes[3].actorName").isNull();
		}
	}

	@Test
	void anOfferWithoutAnOrderAndWithoutRecordedChanges() {
		MvcTestResult found = read("offers", this.offer, "ADMIN");

		assertThat(found).hasStatusOk();
		assertThat(found).bodyJson().extractingPath("$.orderId").isNull();
		assertThat(found).bodyJson().extractingPath("$.orderStatus").isNull();
		assertThat(found).bodyJson().extractingPath("$.changes").asArray().isEmpty();
	}

	private long order() {
		return this.jdbc.queryForObject("""
				insert into orders (offer_id, listing_id, farmer_id, buyer_id, quantity, unit_id, unit_price_lkr,
				                    total_amount_lkr)
				values (?, ?, ?, ?, 40, 5, 150.50, 6020) returning id
				""", Long.class, this.offer, this.listing, this.farmer, this.buyer);
	}

	private void record(Long actorId, String action, String entity, long id) {
		new TransactionTemplate(this.transactions).executeWithoutResult((status) -> this.audit
			.record(new AuditEntry(actorId, action, entity, id, null, null, Map.of("status", "TEST"))));
	}

	private MvcTestResult read(String table, long id, String role) {
		String token = this.issuer.issue(this.farmer, Set.of(role)).value();
		return this.mvc.get()
			.uri("/api/admin/" + table + "/" + id + "/history")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();
	}

}
