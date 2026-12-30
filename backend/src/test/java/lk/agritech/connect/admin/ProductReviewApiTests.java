package lk.agritech.connect.admin;

import java.util.List;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.audit.AuditTestRows;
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
import static org.assertj.core.api.Assertions.tuple;

/**
 * Administrators review the products of dealers (ATC-084): real tokens, the whole
 * security filter chain and a real database. All products and prices are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ProductReviewApiTests {

	private static final String PATH = "/api/admin/products";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData users;

	private long admin;

	private long dealer;

	private long product;

	@BeforeEach
	void createTestData() {
		this.users = new FarmsTestData(this.jdbc);
		deleteAll();
		this.admin = this.users.farmer();
		this.dealer = this.users.farmer();
		this.product = product(this.dealer, "Test Spade");
	}

	@AfterEach
	void deleteAll() {
		for (String table : List.of("notifications", "product_crop_suitability", "input_products",
				"verification_requests", "dealer_profiles")) {
			this.jdbc.update("delete from " + table);
		}
		this.jdbc.update("delete from crops where name_en like 'Test Crop%'");
		this.users.deleteAll();
	}

	@Test
	void waitingProductsComeWithTheLongestWaitingFirst() {
		long second = product(this.dealer, "Test Rake");
		this.jdbc.update("update input_products set updated_at = now() - interval '2 days' where id = ?", second);
		setStatus(product(this.dealer, "Approved"), "ACTIVE");
		setStatus(product(this.dealer, "Refused"), "REJECTED");
		setStatus(product(this.dealer, "Hidden"), "HIDDEN");

		MvcTestResult result = waiting(0);

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson()
			.extractingPath("$.items[*].product.name")
			.asArray()
			.containsExactly("Test Rake", "Test Spade");
		assertThat(result).bodyJson().isLenientlyEqualTo("""
				{"page": 0, "size": 10, "totalItems": 2, "totalPages": 1}
				""");
	}

	@Test
	void anAdministratorSeesWhatTheDealerWrote() {
		assertThat(waiting(0)).bodyJson().isLenientlyEqualTo("""
				{"items": [{"own": false, "businessName": null, "product": {
				  "name": "Test Spade", "brand": null, "description": "A made-up product.", "version": 0,
				  "category": {"nameEn": "Tools"}, "packageSize": 1, "packageUnit": {"nameEn": "Piece"},
				  "priceLkr": 1500.50, "stockQty": 20, "stockStatus": "IN_STOCK", "photoIds": []}}]}
				""");
	}

	@Test
	void theBusinessIsShownOnlyWhileTheDealerIsVerified() {
		verify(this.dealer);
		assertThat(waiting(0)).bodyJson().extractingPath("$.items[0].businessName").isEqualTo("Test Shop");

		this.jdbc.update("update verification_requests set status = 'REMOVED'");
		assertThat(waiting(0)).bodyJson().extractingPath("$.items[0].businessName").isNull();
	}

	@Test
	void thereAreTenProductsOnAPage() {
		for (int number = 0; number < 10; number++) {
			product(this.dealer, "Product " + number);
		}

		assertThat(waiting(0)).bodyJson().extractingPath("$.items").asArray().hasSize(10);
		assertThat(waiting(1)).bodyJson().extractingPath("$.items").asArray().hasSize(1);
		assertThat(waiting(1)).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
	}

	@Test
	void anApprovedProductIsActiveAndItsDealerIsTold() {
		assertThat(approve(this.product, 0)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(this.jdbc.queryForMap("select status, reviewed_by, version from input_products where id = ?",
				this.product))
			.containsEntry("status", "ACTIVE")
			.containsEntry("reviewed_by", this.admin)
			.containsEntry("version", 1);
		assertThat(reviewedAt(this.product)).isTrue();
		assertThat(news("result")).containsExactly("PRODUCT_APPROVED");
		assertThat(news("product")).containsExactly("Test Spade");
		assertThat(new AuditTestRows(this.jdbc).of("input_products", this.product))
			.containsExactly(new AuditTestRows.Row(this.admin, "PRODUCT_APPROVED", null,
					"{\"status\": \"PENDING_REVIEW\"}", "{\"status\": \"ACTIVE\"}"));
		assertThat(waiting(0)).bodyJson().extractingPath("$.items").asArray().isEmpty();
	}

	@Test
	void theCropsTheAdministratorCheckedAreSavedWithTheirSource() {
		List<Integer> crops = List.of(crop("Test Crop A"), crop("Test Crop B"));

		assertThat(approve(this.product, crops, "  Test label  ")).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(this.jdbc.queryForList("select * from product_crop_suitability order by crop_id"))
			.extracting((row) -> row.get("product_id"), (row) -> row.get("crop_id"), (row) -> row.get("verified_by"),
					(row) -> row.get("source_note"))
			.containsExactly(tuple(this.product, crops.get(0), this.admin, "Test label"),
					tuple(this.product, crops.get(1), this.admin, "Test label"));
		assertThat(new AuditTestRows(this.jdbc).of("input_products", this.product)).singleElement()
			.satisfies((row) -> assertThat(row.after()).contains("\"cropSource\": \"Test label\"", "\"cropIds\": ["));
	}

	@Test
	void cropsNeedASource() {
		MvcTestResult result = approve(this.product, List.of(crop("Test Crop A")), "  ");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("cropSource");
		assertNothingDecided();
	}

	@Test
	void onlyActiveCropsCanBeChosenAndEachOnlyOnce() {
		List<Integer> crops = List.of(crop("Test Crop A"), crop("Test Crop B"));
		this.jdbc.update("update crops set is_active = false where id = ?", crops.get(0));

		for (List<Integer> wrong : List.of(List.of(crops.get(0)), List.of(999_999),
				List.of(crops.get(1), crops.get(1)))) {
			MvcTestResult result = approve(this.product, wrong, "Test label");
			assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
			assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("cropIds");
		}
		assertNothingDecided();
	}

	@Test
	void theDealerOfARefusedProductReadsTheReason() {
		assertThat(reject(this.product, 0, "  Test reason  ")).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(statusOf(this.product)).isEqualTo("REJECTED");
		assertThat(news("result")).containsExactly("PRODUCT_REJECTED");
		assertThat(news("reason")).containsExactly("Test reason");
		assertThat(new AuditTestRows(this.jdbc).of("input_products", this.product))
			.containsExactly(new AuditTestRows.Row(this.admin, "PRODUCT_REJECTED", "Test reason",
					"{\"status\": \"PENDING_REVIEW\"}", "{\"status\": \"REJECTED\"}"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "   " })
	void aRefusalNeedsAReason(String reason) {
		MvcTestResult result = reject(this.product, 0, reason);

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("reason");
		assertNothingDecided();
	}

	@Test
	void aReasonHasAtMost500Characters() {
		assertThat(reject(this.product, 0, "a".repeat(501))).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(reject(this.product, 0, "a".repeat(500))).hasStatus(HttpStatus.NO_CONTENT);
	}

	@Test
	void aDecisionNeedsTheVersion() {
		assertThat(send(HttpMethod.POST, PATH + "/" + this.product + "/approve", "{}", this.admin, "ADMIN"))
			.hasStatus(HttpStatus.BAD_REQUEST);
		assertNothingDecided();
	}

	@Test
	void aProductTheDealerChangedMeanwhileIsNotDecided() {
		this.jdbc.update("update input_products set version = 1 where id = ?", this.product);

		assertThat(approve(this.product, 0)).hasStatus(HttpStatus.CONFLICT);
		assertThat(reject(this.product, 0, "Test reason")).hasStatus(HttpStatus.CONFLICT);
		assertNothingDecided();
	}

	@Test
	void aProductIsDecidedOnlyOnce() {
		approve(this.product, 0);

		assertThat(approve(this.product, 1)).hasStatus(HttpStatus.CONFLICT);
		assertThat(reject(this.product, 1, "Test reason")).hasStatus(HttpStatus.CONFLICT);
		assertThat(statusOf(this.product)).isEqualTo("ACTIVE");
		assertThat(news("result")).hasSize(1);
	}

	@Test
	void theDealerHearsAboutEveryNewDecision() {
		reject(this.product, 0, "Test reason");
		// As when the dealer corrects the product
		this.jdbc.update("update input_products set status = 'PENDING_REVIEW', version = 2 where id = ?", this.product);
		approve(this.product, 2);

		assertThat(news("result")).containsExactly("PRODUCT_REJECTED", "PRODUCT_APPROVED");
	}

	@Test
	void nobodyDecidesAboutTheirOwnProduct() {
		long own = product(this.admin, "Own product");

		assertThat(waiting(0)).bodyJson().extractingPath("$.items[*].own").asArray().containsExactly(false, true);
		assertThat(approve(own, 0)).hasStatus(HttpStatus.CONFLICT);
		assertThat(reject(own, 0, "Test reason")).hasStatus(HttpStatus.CONFLICT);
		assertThat(statusOf(own)).isEqualTo("PENDING_REVIEW");
	}

	@Test
	void anUnknownProductIsNotFound() {
		assertThat(approve(this.product + 1000, 0)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@ParameterizedTest
	@ValueSource(strings = { "DEALER", "FARMER", "BUYER", "OFFICER" })
	void otherRolesAreRefused(String role) {
		String body = "{\"version\": 0, \"reason\": \"Test reason\"}";
		String url = PATH + "/" + this.product;

		assertThat(send(HttpMethod.GET, PATH, "", this.admin, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, url + "/approve", body, this.admin, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, url + "/reject", body, this.admin, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertNothingDecided();
	}

	private void assertNothingDecided() {
		assertThat(statusOf(this.product)).isEqualTo("PENDING_REVIEW");
		assertThat(news("result")).isEmpty();
		assertThat(new AuditTestRows(this.jdbc).of("input_products", this.product)).isEmpty();
	}

	private long product(long owner, String name) {
		return this.jdbc.queryForObject("""
				insert into input_products (dealer_id, category_id, name, description, package_size, package_unit_id,
				                            price_lkr, stock_qty, stock_status)
				values (?, 4, ?, 'A made-up product.', 1, 9, 1500.50, 20, 'IN_STOCK') returning id
				""", Long.class, owner, name);
	}

	private void verify(long userId) {
		this.jdbc.update("""
				insert into dealer_profiles (user_id, business_name, registration_number, district_id, contact_phone)
				values (?, 'Test Shop', 'TEST-1', 1, '+94110000000')
				""", userId);
		this.jdbc.update("""
				insert into verification_requests (user_id, role_id, status, decided_at)
				values (?, 3, 'APPROVED', now())
				""", userId);
	}

	private void setStatus(long productId, String status) {
		this.jdbc.update("update input_products set status = ? where id = ?", status, productId);
	}

	private String statusOf(long productId) {
		return this.jdbc.queryForObject("select status from input_products where id = ?", String.class, productId);
	}

	private boolean reviewedAt(long productId) {
		return this.jdbc.queryForObject("select reviewed_at is not null from input_products where id = ?",
				Boolean.class, productId);
	}

	/** One value of each notification of the dealer, the oldest first. */
	private List<String> news(String param) {
		return this.jdbc.queryForList(
				"select params ->> ? from notifications where user_id = ? and type = 'MODERATION' order by id",
				String.class, param, this.dealer);
	}

	private MvcTestResult waiting(int page) {
		return send(HttpMethod.GET, PATH + "?page=" + page, "", this.admin, "ADMIN");
	}

	private MvcTestResult approve(long productId, int version) {
		return send(HttpMethod.POST, PATH + "/" + productId + "/approve", "{\"version\": " + version + "}", this.admin,
				"ADMIN");
	}

	private MvcTestResult approve(long productId, List<Integer> cropIds, String source) {
		return send(HttpMethod.POST, PATH + "/" + productId + "/approve",
				"{\"version\": 0, \"cropIds\": " + cropIds + ", \"cropSource\": \"" + source + "\"}", this.admin,
				"ADMIN");
	}

	private int crop(String name) {
		return this.jdbc.queryForObject("insert into crops (name_en, category) values (?, 'VEGETABLE') returning id",
				Integer.class, name);
	}

	private MvcTestResult reject(long productId, int version, String reason) {
		return send(HttpMethod.POST, PATH + "/" + productId + "/reject",
				"{\"version\": " + version + ", \"reason\": \"" + reason + "\"}", this.admin, "ADMIN");
	}

	private MvcTestResult send(HttpMethod method, String url, String body, long userId, String role) {
		return this.mvc.method(method)
			.uri(url)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(userId, Set.of(role)).value())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

}
