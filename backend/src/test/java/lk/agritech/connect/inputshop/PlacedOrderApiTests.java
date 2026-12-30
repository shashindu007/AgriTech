package lk.agritech.connect.inputshop;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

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
 * Farmers order supplies and ask dealers (ATC-082): real tokens, the whole security
 * filter chain and a real database. All people, products and prices are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class PlacedOrderApiTests {

	private static final String PATH = "/api/inputshop/orders";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper json;

	private FarmsTestData users;

	private long farmer;

	private long dealer;

	private long spade;

	@BeforeEach
	void createTestData() {
		this.users = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.users.farmer();
		this.dealer = this.users.farmer();
		this.jdbc.update("""
				insert into dealer_profiles (user_id, business_name, registration_number, district_id, contact_phone)
				values (?, 'Test Agro', 'TEST-1', 4, '+94110000000')
				""", this.dealer);
		this.jdbc.update("""
				insert into verification_requests (user_id, role_id, status, decided_at)
				values (?, 3, 'APPROVED', now())
				""", this.dealer);
		this.spade = this.jdbc.queryForObject("""
				insert into input_products (dealer_id, category_id, name, description, package_size, package_unit_id,
				                            price_lkr, stock_qty, stock_status, status, reviewed_at)
				values (?, 4, 'Test Spade', 'A made-up product.', 1, 9, 1500.50, 7, 'IN_STOCK', 'ACTIVE', now())
				returning id
				""", Long.class, this.dealer);
	}

	@AfterEach
	void deleteAll() {
		for (String table : List.of("notifications", "input_order_items", "input_orders", "input_products",
				"dealer_shops", "verification_requests", "dealer_profiles")) {
			this.jdbc.update("delete from " + table);
		}
		this.users.deleteAll();
	}

	@Test
	void anOrderKeepsTheProductQuantityUnitPriceAndCollection() {
		MvcTestResult result = place(order(Map.of("message", "  Test words  ")));

		assertThat(result).hasStatus(HttpStatus.CREATED).bodyJson().isLenientlyEqualTo("""
				{"order": {"kind": "ORDER", "status": "NEW", "totalLkr": 3001.00, "collection": "PICKUP",
				   "message": "Test words",
				   "items": [{"productId": %d, "name": "Test Spade", "packageSize": 1,
				              "packageUnit": {"nameEn": "Piece"}, "quantity": 2, "unitPriceLkr": 1500.50}]},
				 "dealer": {"id": %d, "businessName": "Test Agro", "hasShop": false}}
				""".formatted(this.spade, this.dealer));

		this.jdbc.update("update input_products set price_lkr = 9999");
		assertThat(get("/mine/" + id(result), this.farmer)).bodyJson().isLenientlyEqualTo("""
				{"order": {"totalLkr": 3001.00, "items": [{"unitPriceLkr": 1500.50}]}}
				""");
	}

	@Test
	void theDealerIsToldAboutAnOrderAndSeesIt() {
		long order = id(place(order(Map.of("collection", "DELIVERY"))));

		assertThat(this.jdbc.queryForMap("""
				select user_id, type, link, params ->> 'result' as result, params ->> 'product' as product
				from notifications
				""")).containsEntry("user_id", this.dealer)
			.containsEntry("type", "ORDER_STATUS")
			.containsEntry("link", "/shop/orders/" + order)
			.containsEntry("result", "INPUT_ORDER_RECEIVED")
			.containsEntry("product", "Test Spade");
		assertThat(send(this.mvc.get().uri(PATH + "/received/" + order), this.dealer, "DEALER")).bodyJson()
			.extractingPath("$.order.collection")
			.isEqualTo("DELIVERY");
	}

	@Test
	void anEnquiryNeedsOnlyAQuestionAlsoForAProductThatIsOutOfStock() {
		this.jdbc.update("update input_products set stock_qty = 0, stock_status = 'OUT'");

		MvcTestResult result = place(enquiry("When do you have it again?"));

		assertThat(result).hasStatus(HttpStatus.CREATED).bodyJson().isLenientlyEqualTo("""
				{"order": {"kind": "ENQUIRY", "status": "NEW", "totalLkr": null, "collection": null,
				   "message": "When do you have it again?", "items": [{"name": "Test Spade"}]}}
				""");
		assertThat(this.jdbc.queryForObject("select params ->> 'result' from notifications", String.class))
			.isEqualTo("INPUT_ENQUIRY_RECEIVED");
	}

	@Test
	void nobodyCanOrderMoreThanTheStock() {
		assertThat(place(order(Map.of("quantity", 7)))).hasStatus(HttpStatus.CREATED);

		MvcTestResult result = place(order(Map.of("quantity", 8)));

		assertThat(result).hasStatus(HttpStatus.CONFLICT).bodyJson().extractingPath("$.code").isEqualTo("CONFLICT");
		// How many are left is only for the dealer
		assertThat(result).bodyJson().extractingPath("$.detail").asString().doesNotContain("7");
		assertThat(orders()).isOne();
	}

	@Test
	void whatIsOutOfStockCannotBeOrdered() {
		this.jdbc.update("update input_products set stock_qty = 0, stock_status = 'OUT'");

		assertThat(place(order(Map.of("quantity", 1)))).hasStatus(HttpStatus.CONFLICT);
		assertNothingHappened();
	}

	@Test
	void aPriceTheFarmerDidNotSeeIsNotOrdered() {
		this.jdbc.update("update input_products set price_lkr = 1600");

		assertThat(place(order(Map.of()))).hasStatus(HttpStatus.CONFLICT)
			.bodyJson()
			.extractingPath("$.code")
			.isEqualTo("PRICE_CHANGED");
		assertNothingHappened();
	}

	@Test
	void aDealerCannotOrderTheOwnProduct() {
		assertThat(send(post(order(Map.of())), this.dealer, "FARMER")).hasStatus(HttpStatus.CONFLICT)
			.bodyJson()
			.extractingPath("$.code")
			.isEqualTo("OWN_LISTING");
		assertNothingHappened();
	}

	@ParameterizedTest
	@ValueSource(strings = { "update input_products set status = 'HIDDEN'",
			"update input_products set status = 'PENDING_REVIEW'",
			"update verification_requests set status = 'REMOVED'" })
	void aProductFarmersCannotSeeCannotBeOrdered(String change) {
		this.jdbc.update(change);

		assertThat(place(order(Map.of()))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(place(enquiry("Test question"))).hasStatus(HttpStatus.NOT_FOUND);
		assertNothingHappened();
	}

	@Test
	void whatIsMissingOrWrongIsRefused() {
		assertRefused(without("quantity"), "quantity");
		assertRefused(without("collection"), "collection");
		assertRefused(without("seenPriceLkr"), "seenPriceLkr");
		assertRefused(without("productId"), "productId");
		assertRefused(without("kind"), "kind");
		assertRefused(order(Map.of("quantity", 0)), "quantity");
		assertRefused(order(Map.of("message", "x".repeat(1001))), "message");
		assertRefused(enquiry("  "), "message");
		assertRefused(order(Map.of("kind", "ENQUIRY", "message", "Test question")), "kind");
		assertNothingHappened();
	}

	@Test
	void aTotalThatIsTooBigIsRefused() {
		this.jdbc.update("update input_products set price_lkr = 9999999999, stock_qty = 1000000");

		assertRefused(order(Map.of("quantity", 1000000, "seenPriceLkr", 9999999999L)), "quantity");
	}

	@Test
	void theAuditHistoryHasTheOrderButNotTheMessage() {
		long order = id(place(order(Map.of("message", "Call 0110000000"))));

		Map<String, Object> row = this.jdbc.queryForMap("""
				select actor_id, action, after_data ->> 'quantity' as quantity, after_data::text as after
				from audit_logs where entity = 'input_orders' and entity_id = ?
				""", order);

		assertThat(row).containsEntry("actor_id", this.farmer)
			.containsEntry("action", "INPUT_ORDER_PLACED")
			.containsEntry("quantity", "2");
		assertThat((String) row.get("after")).doesNotContain("0110000000");
	}

	@Test
	void aFarmerSeesOnlyTheOwnOrdersTheNewestFirst() {
		long first = id(place(order(Map.of())));
		long second = id(place(enquiry("Test question")));
		long stranger = this.users.farmer();

		assertThat(get("/mine", this.farmer)).bodyJson().isLenientlyEqualTo("""
				{"items": [{"order": {"id": %d}}, {"order": {"id": %d}}], "page": 0, "totalItems": 2, "totalPages": 1}
				""".formatted(second, first));
		assertThat(get("/mine?size=1&page=1", this.farmer)).bodyJson()
			.extractingPath("$.items[*].order.id")
			.asArray()
			.containsExactly((int) first);
		assertThat(get("/mine", stranger)).bodyJson().extractingPath("$.totalItems").isEqualTo(0);
		assertThat(get("/mine/" + first, stranger)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void anOrderStaysWhenTheDealerIsGoneButTheNameDoesNot() {
		this.jdbc.update(
				"insert into dealer_shops (dealer_id, address, contact_phone) values (?, 'Test', '+94110000000')",
				this.dealer);
		long order = id(place(order(Map.of())));
		assertThat(get("/mine/" + order, this.farmer)).bodyJson().extractingPath("$.dealer.hasShop").isEqualTo(true);

		this.jdbc.update("update users set status = 'SUSPENDED' where id = ?", this.dealer);

		assertThat(get("/mine/" + order, this.farmer)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				{"dealer": {"businessName": null, "hasShop": false}}
				""");
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersOrder(String role) {
		assertThat(send(post(order(Map.of())), this.farmer, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(this.mvc.get().uri(PATH + "/mine"), this.farmer, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(post(order(Map.of())).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private Map<String, Object> order(Map<String, Object> changes) {
		Map<String, Object> order = new HashMap<>(Map.of("kind", "ORDER", "productId", this.spade, "quantity", 2,
				"seenPriceLkr", 1500.5, "collection", "PICKUP"));
		order.putAll(changes);
		return order;
	}

	private Map<String, Object> without(String field) {
		Map<String, Object> order = order(Map.of());
		order.remove(field);
		return order;
	}

	private Map<String, Object> enquiry(String message) {
		return Map.of("kind", "ENQUIRY", "productId", this.spade, "message", message);
	}

	private MvcTestResult place(Map<String, Object> request) {
		return send(post(request), this.farmer, "FARMER");
	}

	private MockMvcTester.MockMvcRequestBuilder post(Map<String, Object> request) {
		return this.mvc.post()
			.uri(PATH)
			.contentType(MediaType.APPLICATION_JSON)
			.content(this.json.writeValueAsString(request));
	}

	private MvcTestResult get(String url, long userId) {
		return send(this.mvc.get().uri(PATH + url), userId, "FARMER");
	}

	private MvcTestResult send(MockMvcTester.MockMvcRequestBuilder request, long userId, String role) {
		return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(userId, Set.of(role)).value())
			.exchange();
	}

	private void assertRefused(Map<String, Object> request, String field) {
		assertThat(place(request)).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo(field);
	}

	private void assertNothingHappened() {
		assertThat(orders()).isZero();
		assertThat(this.jdbc.queryForObject("select count(*) from notifications", Integer.class)).isZero();
	}

	private int orders() {
		return this.jdbc.queryForObject("select count(*) from input_orders", Integer.class);
	}

	private static long id(MvcTestResult result) {
		String body = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
		return ((Number) JsonPath.read(body, "$.order.id")).longValue();
	}

}
