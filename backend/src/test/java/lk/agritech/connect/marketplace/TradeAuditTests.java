package lk.agritech.connect.marketplace;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.accounts.events.UserSuspended;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.finance.SaleIncomeTestData;
import lk.agritech.connect.marketplace.internal.job.OfferExpiryJob;
import lk.agritech.connect.shared.audit.AuditTestRows;
import lk.agritech.connect.shared.audit.AuditTestRows.Row;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every change of an offer and an order leaves one row in the audit history (ATC-075):
 * the real requests, jobs and events, and the rows in a real database. The listing has 60
 * kg. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class TradeAuditTests {

	private static final String FARMER = "FARMER";

	private static final String BUYER = "BUYER";

	private static final LocalDate DATE = LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(5);

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private OfferExpiryJob expiry;

	@Autowired
	private ListingModerationApi moderation;

	@Autowired
	private ApplicationEventPublisher publisher;

	@Autowired
	private PlatformTransactionManager transactions;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private long listing;

	@BeforeEach
	void createListing() {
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
				values (?, 'PLANNED', ?, ?, 60, 60, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, cycleId, beans);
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
		this.farms.deleteAll();
	}

	@Test
	void theWholeSaleIsRecordedStepByStep() {
		long offer = submit("150.50", "40", "Private notes");
		change(offer, "160", "30", 1);
		change(offer, "160", "30", 2);
		long order = accept(offer, 2);
		ok(FARMER, HttpMethod.PUT, "/orders/" + order + "/collection-date", date(DATE));
		ok(BUYER, HttpMethod.POST, "/orders/" + order + "/confirm-date", date(DATE));
		ok(FARMER, HttpMethod.PUT, "/orders/" + order + "/final-quantity", "{ \"finalQuantity\": 28 }");
		ok(BUYER, HttpMethod.POST, "/orders/" + order + "/complete", "{ \"finalQuantity\": 28 }");

		List<Row> ofOffer = history("offers", offer);
		assertThat(ofOffer).extracting(Row::action).containsExactly("OFFER_SENT", "OFFER_CHANGED", "OFFER_ACCEPTED");
		assertThat(ofOffer).extracting(Row::actorId).containsExactly(this.buyer, this.buyer, this.farmer);
		assertThat(ofOffer.get(0).before()).isNull();
		assertThat(ofOffer.get(0).after()).contains("\"pricePerUnit\": 150.50", "\"quantity\": 40",
				"\"notes\": \"GIVEN\"");
		assertThat(ofOffer.get(1).before()).contains("\"pricePerUnit\": 150.50", "\"quantity\": 40");
		assertThat(ofOffer.get(1).after()).contains("\"pricePerUnit\": 160", "\"quantity\": 30", "\"notes\": \"NONE\"");
		assertThat(ofOffer.get(2).after()).isEqualTo("{\"status\": \"ACCEPTED\"}");

		List<Row> ofOrder = history("orders", order);
		assertThat(ofOrder).extracting(Row::action)
			.containsExactly("ORDER_CREATED", "ORDER_DATE_SUGGESTED", "ORDER_DATE_CONFIRMED", "ORDER_QUANTITY_ENTERED",
					"ORDER_COMPLETED");
		assertThat(ofOrder).extracting(Row::actorId)
			.containsExactly(this.farmer, this.farmer, this.buyer, this.farmer, this.buyer);
		assertThat(ofOrder.get(0).after()).contains("\"offerId\": " + offer, "\"status\": \"OFFER_ACCEPTED\"");
		assertThat(ofOrder.get(1).after()).contains("\"collectionDate\": \"" + DATE + "\"");
		assertThat(ofOrder.get(2).after()).contains("\"status\": \"READY_FOR_COLLECTION\"");
		assertThat(ofOrder.get(3).after()).contains("\"quantity\": 28");
		assertThat(ofOrder.get(4).before()).contains("\"quantity\": 30", "\"total\": 4800");
		assertThat(ofOrder.get(4).after()).contains("\"status\": \"COMPLETED\"", "\"quantity\": 28", "\"total\": 4480");
	}

	@Test
	void whatPeopleWriteIsNeverCopied() {
		long offer = submit("150.50", "40", "Private notes");
		long order = accept(offer, 1);
		ok(BUYER, HttpMethod.POST, "/orders/" + order + "/cancel", "{ \"reason\": \"Private reason\" }");

		assertThat(history("orders", order)).extracting(Row::action)
			.containsExactly("ORDER_CREATED", "ORDER_CANCELLED");
		assertThat(history("orders", order).toString() + history("offers", offer)).doesNotContain("Private");
	}

	@Test
	void changedNotesAreRecordedWithoutTheirText() {
		long offer = submit("150", "40", "Private notes");
		ok(BUYER, HttpMethod.PUT, "/offers/" + offer, terms("150", "40", "Other private notes", 1));

		Row last = history("offers", offer).getLast();
		assertThat(last.before()).contains("\"notes\": \"GIVEN\"").doesNotContain("rivate");
		assertThat(last.after()).contains("\"notes\": \"CHANGED\"").doesNotContain("rivate");
	}

	@Test
	void withdrawingAndRejectingNameThePersonWhoDidIt() {
		long withdrawn = submit("150", "40", null);
		ok(BUYER, HttpMethod.POST, "/offers/" + withdrawn + "/withdraw", "");
		long rejected = submit("150", "40", null);
		ok(FARMER, HttpMethod.POST, "/offers/" + rejected + "/reject", "{ \"revisionNo\": 1 }");

		assertLast(withdrawn, "OFFER_WITHDRAWN", this.buyer, "{\"status\": \"WITHDRAWN\"}");
		assertLast(rejected, "OFFER_REJECTED", this.farmer, "{\"status\": \"REJECTED\"}");
	}

	@Test
	void aStepThatIsRefusedLeavesNothing() {
		long offer = submit("150", "40", null);

		assertThat(send(FARMER, HttpMethod.POST, "/offers/" + offer + "/accept", "{ \"revisionNo\": 9 }"))
			.hasStatus(HttpStatus.CONFLICT);

		assertThat(history("offers", offer)).hasSize(1);
	}

	@Test
	void theJobRecordsAnExpiredOfferOnce() {
		long over = offerThatIsOver();
		long open = this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at)
				values (?, ?, 150, 10, 1500, timestamptz '2099-01-31 18:29:59Z') returning id
				""", Long.class, this.listing, this.farms.farmer());

		this.expiry.expire();
		this.expiry.expire();

		assertThat(history("offers", over)).hasSize(1);
		assertLast(over, "OFFER_EXPIRED", null, "{\"status\": \"EXPIRED\"}");
		assertThat(history("offers", open)).isEmpty();
	}

	@Test
	void aNewOfferRecordsThatTheOldOneExpired() {
		long over = offerThatIsOver();

		submit("150", "40", null);

		assertLast(over, "OFFER_EXPIRED", null, "{\"status\": \"EXPIRED\"}");
	}

	@Test
	void anOfferThatEndsWithItsListingSaysWhy() {
		long offer = submit("150", "40", null);
		long admin = this.farms.farmer();

		this.moderation.remove(this.listing, admin, "Private reason");

		assertLast(offer, "OFFER_ENDED", null, "{\"status\": \"REJECTED\", \"because\": \"LISTING_REMOVED\"}");
	}

	@Test
	void anOfferThatEndsWithASuspendedAccountSaysWhoseAccount() {
		long received = submit("150", "40", null);
		suspend(this.farmer);
		assertLast(received, "OFFER_ENDED", null, "{\"status\": \"REJECTED\", \"because\": \"FARMER_SUSPENDED\"}");

		this.jdbc.update("update produce_listings set status = 'ACTIVE'");
		long sent = submit("150", "40", null);
		suspend(this.buyer);
		assertLast(sent, "OFFER_ENDED", null, "{\"status\": \"WITHDRAWN\", \"because\": \"BUYER_SUSPENDED\"}");
	}

	private void assertLast(long offer, String action, Long actor, String after) {
		assertThat(history("offers", offer).getLast())
			.isEqualTo(new Row(actor, action, null, "{\"status\": \"PENDING\"}", after));
	}

	private void suspend(long userId) {
		new TransactionTemplate(this.transactions)
			.executeWithoutResult((status) -> this.publisher.publishEvent(new UserSuspended(userId, "Private reason")));
	}

	private long offerThatIsOver() {
		return this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at)
				values (?, ?, 150, 10, 1500, ?) returning id
				""", Long.class, this.listing, this.buyer, Instant.now().minusSeconds(1).atOffset(ZoneOffset.UTC));
	}

	private List<Row> history(String entity, long id) {
		return new AuditTestRows(this.jdbc).of(entity, id);
	}

	private long submit(String price, String quantity, String notes) {
		ok(BUYER, HttpMethod.POST, "/listings/" + this.listing + "/offers", terms(price, quantity, notes, null));
		return this.jdbc.queryForObject("select max(id) from offers", Long.class);
	}

	private void change(long offer, String price, String quantity, int revision) {
		ok(BUYER, HttpMethod.PUT, "/offers/" + offer, terms(price, quantity, null, revision));
	}

	private long accept(long offer, int revision) {
		ok(FARMER, HttpMethod.POST, "/offers/" + offer + "/accept", "{ \"revisionNo\": " + revision + " }");
		return this.jdbc.queryForObject("select id from orders where offer_id = ?", Long.class, offer);
	}

	private static String terms(String price, String quantity, String notes, Integer revision) {
		return """
				{ "pricePerUnit": %s, "quantity": %s, "lastDay": "%s", "notes": %s, "revisionNo": %s }
				""".formatted(price, quantity, DATE, (notes != null) ? "\"" + notes + "\"" : null, revision);
	}

	private static String date(LocalDate date) {
		return "{ \"collectionDate\": \"" + date + "\" }";
	}

	private void ok(String side, HttpMethod method, String path, String body) {
		assertThat(send(side, method, path, body)).hasStatus2xxSuccessful();
	}

	private MvcTestResult send(String side, HttpMethod method, String path, String body) {
		String token = this.issuer.issue(side.equals(FARMER) ? this.farmer : this.buyer, Set.of(side)).value();
		return this.mvc.method(method)
			.uri("/api/marketplace" + path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

}
