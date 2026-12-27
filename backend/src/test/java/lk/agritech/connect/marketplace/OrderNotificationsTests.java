package lk.agritech.connect.marketplace;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.finance.SaleIncomeTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The other side hears about every step of an order (ATC-070): the real requests, and the
 * notifications they leave in a real database. The order is 40 kg, just accepted. Crops,
 * farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class OrderNotificationsTests {

	private static final String FARMER = "FARMER";

	private static final String BUYER = "BUYER";

	private static final LocalDate DATE = LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(5);

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private long order;

	@BeforeEach
	void createOrder() {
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
		long listing = this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 200, 160, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, cycleId, beans);
		long offer = this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, status)
				values (?, ?, 150.50, 40, 6020, timestamptz '2099-01-31 18:29:59Z', 'ACCEPTED') returning id
				""", Long.class, listing, this.buyer);
		this.order = this.jdbc.queryForObject("""
				insert into orders (offer_id, listing_id, farmer_id, buyer_id, quantity, unit_id, unit_price_lkr,
				                    total_amount_lkr)
				values (?, ?, ?, ?, 40, 5, 150.50, 6020) returning id
				""", Long.class, offer, listing, this.farmer, this.buyer);
	}

	@AfterEach
	void deleteAll() {
		SaleIncomeTestData.deleteAll(this.jdbc);
		this.jdbc.update("delete from order_status_history");
		this.jdbc.update("delete from orders");
		this.jdbc.update("delete from offer_revisions");
		this.jdbc.update("delete from offers");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		// Takes their notifications along
		this.farms.deleteAll();
	}

	@Test
	void theBuyerHearsAboutEverySuggestedDateAlsoAnEarlierOneAgain() {
		suggestDate(DATE);
		suggestDate(DATE.plusDays(1));
		suggestDate(DATE);

		assertThat(heard(this.buyer)).containsExactly("AWAITING_CONFIRMATION", "AWAITING_CONFIRMATION",
				"AWAITING_CONFIRMATION");
		assertThat(heard(this.farmer)).isEmpty();
	}

	@Test
	void nobodyHearsAboutTheSameDateAgain() {
		suggestDate(DATE);
		suggestDate(DATE);

		assertThat(heard(this.buyer)).hasSize(1);
	}

	@Test
	void theFarmerHearsThatTheDateIsConfirmed() {
		suggestDate(DATE);

		assertThat(send(HttpMethod.POST, "/confirm-date", BUYER, "{ \"collectionDate\": \"" + DATE + "\" }"))
			.hasStatusOk();

		assertThat(heard(this.farmer)).containsExactly("READY_FOR_COLLECTION");
	}

	@ParameterizedTest
	@ValueSource(strings = { FARMER, BUYER })
	void theOtherSideHearsThatAFinalQuantityWaits(String side) {
		makeReady();

		finalQuantity(side, 38);
		finalQuantity(side, 38);
		finalQuantity(side, 37);

		assertThat(heard(other(side))).containsExactly("FINAL_QUANTITY", "FINAL_QUANTITY");
		assertThat(heard(user(side))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { FARMER, BUYER })
	void theOtherSideHearsThatTheSaleIsCompleted(String side) {
		makeReady();
		finalQuantity(side.equals(FARMER) ? BUYER : FARMER, 38);

		assertThat(send(HttpMethod.POST, "/complete", side, "{ \"finalQuantity\": 38 }")).hasStatusOk();

		assertThat(heard(other(side))).containsExactly("COMPLETED");
		assertThat(heard(user(side))).containsExactly("FINAL_QUANTITY");
	}

	@ParameterizedTest
	@ValueSource(strings = { FARMER, BUYER })
	void theOtherSideHearsThatTheOrderIsCancelled(String side) {
		assertThat(send(HttpMethod.POST, "/cancel", side, "{ \"reason\": \"Private reason\" }")).hasStatusOk();

		assertThat(heard(other(side))).containsExactly("CANCELLED");
		assertThat(heard(user(side))).isEmpty();
	}

	@Test
	void theNotificationOpensTheOrderAndNamesTheCropButNothingPrivate() {
		assertThat(send(HttpMethod.POST, "/cancel", BUYER, "{ \"reason\": \"Private reason\" }")).hasStatusOk();

		assertThat(this.jdbc.queryForList("select link from notifications", String.class))
			.containsExactly("/market/orders/" + this.order);
		assertThat(this.jdbc.queryForList("select params::text from notifications", String.class)).singleElement()
			.asString()
			.contains("Test Beans")
			.doesNotContain("Private reason", "Test Farmer", "example.com");
	}

	@Test
	void nobodyHearsAboutAStepThatWasRefused() {
		assertThat(send(HttpMethod.POST, "/confirm-date", BUYER, "{ \"collectionDate\": \"" + DATE + "\" }"))
			.hasStatus(HttpStatus.CONFLICT);

		assertThat(this.jdbc.queryForObject("select count(*) from notifications", Integer.class)).isZero();
	}

	private List<String> heard(long userId) {
		return this.jdbc.queryForList("""
				select params ->> 'result' from notifications where user_id = ? and type = 'ORDER_STATUS' order by id
				""", String.class, userId);
	}

	private long user(String side) {
		return side.equals(FARMER) ? this.farmer : this.buyer;
	}

	private long other(String side) {
		return side.equals(FARMER) ? this.buyer : this.farmer;
	}

	private void makeReady() {
		this.jdbc.update("update orders set status = 'READY_FOR_COLLECTION', collection_date = ?", DATE);
	}

	private void suggestDate(LocalDate date) {
		assertThat(send(HttpMethod.PUT, "/collection-date", FARMER, "{ \"collectionDate\": \"" + date + "\" }"))
			.hasStatusOk();
	}

	private void finalQuantity(String side, int quantity) {
		assertThat(send(HttpMethod.PUT, "/final-quantity", side, "{ \"finalQuantity\": " + quantity + " }"))
			.hasStatusOk();
	}

	private MvcTestResult send(HttpMethod method, String step, String side, String body) {
		String token = this.issuer.issue(user(side), Set.of(side)).value();
		return this.mvc.method(method)
			.uri("/api/marketplace/orders/" + this.order + step)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

}
