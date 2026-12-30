package lk.agritech.connect.inputshop;

import java.util.List;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Dealers handle the orders they received (ATC-083): real tokens, the whole security
 * filter chain and a real database. All people, products and prices are made up. The
 * orders are written to the database here, because placing one is ATC-082.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ReceivedOrderApiTests {

	private static final String PATH = "/api/inputshop/orders/received";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData users;

	private long farmer;

	private long dealer;

	private long otherDealer;

	private long spade;

	@BeforeEach
	void createTestData() {
		this.users = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.users.farmer();
		this.dealer = dealer("Test Agro");
		this.otherDealer = dealer("Test Supplies");
		this.spade = product(this.dealer, "Test Spade");
	}

	@AfterEach
	void deleteAll() {
		for (String table : List.of("notifications", "input_order_items", "input_orders", "input_products",
				"dealer_shops", "verification_requests", "dealer_profiles", "privacy_settings")) {
			this.jdbc.update("delete from " + table);
		}
		this.users.deleteAll();
	}

	@Test
	void aDealerSeesOnlyTheirOwnOrders() {
		long mine = order(this.dealer, "NEW");
		long theirs = order(this.otherDealer, "NEW");

		assertThat(get("")).bodyJson().extractingPath("$.items[*].id").asArray().containsExactly((int) mine);
		assertThat(get("/" + mine)).hasStatusOk();
		assertThat(get("/" + theirs)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(change(theirs, "NEW", "CONFIRMED", null)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(status(theirs)).isEqualTo("NEW");
		assertThat(newsOf(this.farmer)).isEmpty();
	}

	@Test
	void theListHasAllStatusesWithTheirCountsAndTheNewestFirst() {
		long first = order(this.dealer, "NEW");
		long second = order(this.dealer, "READY");
		long third = order(this.dealer, "NEW");

		assertThat(get("?size=2")).bodyJson().isLenientlyEqualTo("""
				{"items": [{"id": %d}, {"id": %d}], "page": 0, "size": 2, "totalItems": 3, "totalPages": 2,
				 "counts": [{"status": "NEW", "count": 2}, {"status": "CONFIRMED", "count": 0},
				            {"status": "READY", "count": 1}, {"status": "COMPLETED", "count": 0},
				            {"status": "CANCELLED", "count": 0}]}
				""".formatted(third, second));
		assertThat(get("?size=2&page=1")).bodyJson()
			.extractingPath("$.items[*].id")
			.asArray()
			.containsExactly((int) first);
		assertThat(get("?status=READY")).bodyJson().isLenientlyEqualTo("""
				{"items": [{"id": %d}], "totalItems": 1, "totalPages": 1}
				""".formatted(second));
	}

	@Test
	void withoutOrdersTheListIsEmpty() {
		assertThat(get("")).bodyJson().isLenientlyEqualTo("""
				{"items": [], "totalItems": 0, "totalPages": 0}
				""");
	}

	@Test
	void anOrderShowsThePriceFromTheDayItWasPlaced() {
		long order = order(this.dealer, "NEW");
		this.jdbc.update("update input_products set price_lkr = 9999 where id = ?", this.spade);

		assertThat(get("/" + order)).bodyJson().isLenientlyEqualTo("""
				{"order": {"kind": "ORDER", "status": "NEW", "totalLkr": 3000.00, "message": "Test message",
				  "items": [{"name": "Test Spade", "packageSize": 1, "packageUnit": {"nameEn": "Piece"},
				             "quantity": 2, "unitPriceLkr": 1500.00}]},
				 "nextStatuses": ["CONFIRMED", "CANCELLED"]}
				""");
	}

	@Test
	void theDealerSeesOnlyTheContactDetailsTheFarmerShares() {
		long order = order(this.dealer, "NEW");

		assertThat(get("/" + order)).bodyJson().isLenientlyEqualTo("""
				{"farmer": {"name": null, "phone": null, "email": null, "village": null}}
				""");

		this.jdbc.update("insert into privacy_settings (user_id, share_name) values (?, true)", this.farmer);

		assertThat(get("/" + order)).bodyJson().isLenientlyEqualTo("""
				{"farmer": {"name": "Test Farmer 1", "phone": null, "email": null, "village": null}}
				""");
		assertThat(get("")).bodyText().doesNotContain("Test Farmer");
	}

	@Test
	void theFarmerIsToldAboutEveryStep() {
		long order = order(this.dealer, "NEW");

		assertThat(change(order, "NEW", "CONFIRMED", null)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				{"order": {"status": "CONFIRMED"}, "nextStatuses": ["READY", "CANCELLED"]}
				""");
		assertThat(change(order, "CONFIRMED", "READY", null)).hasStatusOk();
		assertThat(change(order, "READY", "COMPLETED", null)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				{"order": {"status": "COMPLETED"}, "nextStatuses": []}
				""");

		assertThat(newsOf(this.farmer)).containsExactly("INPUT_ORDER_CONFIRMED", "INPUT_ORDER_READY",
				"INPUT_ORDER_COMPLETED");
		assertThat(newsOf(this.dealer)).isEmpty();
		assertThat(this.jdbc.queryForList("select distinct params ->> 'dealer' || ' ' || link from notifications",
				String.class))
			.containsExactly("Test Agro /supplies");
	}

	@Test
	void theNewsLeadsToTheShopWhenTheDealerHasOne() {
		this.jdbc.update(
				"insert into dealer_shops (dealer_id, address, contact_phone) values (?, 'Test Road', '+94110000000')",
				this.dealer);

		change(order(this.dealer, "CONFIRMED"), "CONFIRMED", "READY", null);

		assertThat(this.jdbc.queryForObject("select link from notifications", String.class))
			.isEqualTo("/shops/" + this.dealer);
	}

	@Test
	void anEnquiryIsAnswered() {
		long enquiry = this.jdbc.queryForObject("""
				insert into input_orders (buyer_id, dealer_id, kind, message)
				values (?, ?, 'ENQUIRY', 'Test question') returning id
				""", Long.class, this.farmer, this.dealer);

		assertThat(get("/" + enquiry)).bodyJson().isLenientlyEqualTo("""
				{"order": {"kind": "ENQUIRY", "totalLkr": null, "message": "Test question", "items": []},
				 "nextStatuses": ["COMPLETED", "CANCELLED"]}
				""");
		assertThat(change(enquiry, "NEW", "CONFIRMED", null)).hasStatus(HttpStatus.CONFLICT);
		assertThat(change(enquiry, "NEW", "COMPLETED", null)).hasStatusOk();
		assertThat(newsOf(this.farmer)).containsExactly("INPUT_ENQUIRY_COMPLETED");
	}

	@Test
	void theReasonOfACancellationGoesToTheFarmerAndTheAuditHistory() {
		long order = order(this.dealer, "CONFIRMED");

		assertThat(change(order, "CONFIRMED", "CANCELLED", " Test reason ")).hasStatusOk();

		assertThat(this.jdbc.queryForObject("select params ->> 'reason' from notifications", String.class))
			.isEqualTo("Test reason");
		assertThat(this.jdbc.queryForMap("""
				select actor_id, action, reason, before_data ->> 'status' as before, after_data ->> 'status' as after
				from audit_logs where entity = 'input_orders' and entity_id = ?
				""", order)).containsEntry("actor_id", this.dealer)
			.containsEntry("action", "INPUT_ORDER_STATUS_CHANGED")
			.containsEntry("reason", "Test reason")
			.containsEntry("before", "CONFIRMED")
			.containsEntry("after", "CANCELLED");
	}

	@ParameterizedTest
	@ValueSource(strings = { "{\"seenStatus\": \"NEW\", \"status\": \"CANCELLED\"}",
			"{\"seenStatus\": \"NEW\", \"status\": \"CANCELLED\", \"reason\": \"  \"}" })
	void cancellingNeedsAReason(String body) {
		long order = order(this.dealer, "NEW");

		assertThat(post(order, body)).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("reason");
		assertThat(status(order)).isEqualTo("NEW");
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"seenStatus\": \"NEW\"}", "{\"status\": \"CONFIRMED\"}",
			"{\"seenStatus\": \"NEW\", \"status\": \"SENT\"}" })
	void aRequestThatIsNotCompleteIsRefused(String body) {
		assertThat(post(order(this.dealer, "NEW"), body)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void aVeryLongReasonIsRefused() {
		assertThat(change(order(this.dealer, "NEW"), "NEW", "CANCELLED", "x".repeat(501)))
			.hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void anOldPageOrAnImpossibleStepChangesNothing() {
		long order = order(this.dealer, "READY");

		for (MvcTestResult refused : List.of(change(order, "NEW", "CONFIRMED", null),
				change(order, "CONFIRMED", "CANCELLED", "Test reason"), change(order, "READY", "NEW", null),
				change(order, "READY", "READY", null))) {
			assertThat(refused).hasStatus(HttpStatus.CONFLICT)
				.bodyJson()
				.extractingPath("$.code")
				.isEqualTo("ORDER_CHANGED");
		}
		assertThat(status(order)).isEqualTo("READY");
		assertThat(newsOf(this.farmer)).isEmpty();
		assertThat(this.jdbc.queryForObject(
				"select count(*) from audit_logs where entity = 'input_orders' and entity_id = ?", Integer.class,
				order))
			.isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "?page=-1", "?size=0", "?size=101", "?status=SENT", "/x" })
	void wrongParametersAreRefused(String url) {
		assertThat(get(url)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "OFFICER", "ADMIN" })
	void onlyDealersHaveReceivedOrders(String role) {
		long order = order(this.dealer, "NEW");

		assertThat(this.mvc.get().uri(PATH).header(HttpHeaders.AUTHORIZATION, token(role)).exchange())
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(this.mvc.get().uri(PATH + "/" + order).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private MvcTestResult get(String url) {
		return this.mvc.get().uri(PATH + url).header(HttpHeaders.AUTHORIZATION, token("DEALER")).exchange();
	}

	private MvcTestResult change(long orderId, String seen, String next, String reason) {
		String text = (reason != null) ? "\"" + reason + "\"" : "null";
		return post(orderId, """
				{"seenStatus": "%s", "status": "%s", "reason": %s}
				""".formatted(seen, next, text));
	}

	private MvcTestResult post(long orderId, String body) {
		return this.mvc.post()
			.uri(PATH + "/" + orderId + "/status")
			.header(HttpHeaders.AUTHORIZATION, token("DEALER"))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	private String token(String role) {
		return "Bearer " + this.issuer.issue(this.dealer, Set.of(role)).value();
	}

	private String status(long orderId) {
		return this.jdbc.queryForObject("select status from input_orders where id = ?", String.class, orderId);
	}

	private List<String> newsOf(long userId) {
		return this.jdbc.queryForList(
				"select params ->> 'result' from notifications where user_id = ? and type = 'ORDER_STATUS' order by id",
				String.class, userId);
	}

	private long dealer(String business) {
		long userId = this.users.farmer();
		this.jdbc.update("""
				insert into dealer_profiles (user_id, business_name, registration_number, district_id, contact_phone)
				values (?, ?, 'TEST-1' || ?, 4, '+94110000000')
				""", userId, business, String.valueOf(userId));
		this.jdbc.update("""
				insert into verification_requests (user_id, role_id, status, decided_at)
				values (?, 3, 'APPROVED', now())
				""", userId);
		return userId;
	}

	private long product(long dealerId, String name) {
		return this.jdbc.queryForObject("""
				insert into input_products (dealer_id, category_id, name, description, package_size, package_unit_id,
				                            price_lkr, stock_qty, stock_status, status, reviewed_at)
				values (?, 4, ?, 'A made-up product.', 1, 9, 1500, 7, 'IN_STOCK', 'ACTIVE', now())
				returning id
				""", Long.class, dealerId, name);
	}

	/** An order of 2 spades. A later one is newer. */
	private long order(long dealerId, String status) {
		long order = this.jdbc.queryForObject("""
				insert into input_orders (buyer_id, dealer_id, kind, status, total_lkr, message)
				values (?, ?, 'ORDER', ?, 3000, 'Test message') returning id
				""", Long.class, this.farmer, dealerId, status);
		this.jdbc.update("""
				insert into input_order_items (order_id, product_id, quantity, unit_price_lkr) values (?, ?, 2, 1500)
				""", order, this.spade);
		return order;
	}

}
