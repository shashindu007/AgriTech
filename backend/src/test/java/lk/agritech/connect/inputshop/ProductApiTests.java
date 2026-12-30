package lk.agritech.connect.inputshop;

import java.io.UnsupportedEncodingException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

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
 * The products of a dealer (ATC-078): real tokens, the whole security filter chain and a
 * real database. All products and prices are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ProductApiTests {

	private static final String PRODUCTS = "/api/inputshop/products";

	private static final String MINE = PRODUCTS + "/mine";

	private static final int TOOLS = 4;

	private static final int KILOGRAM = 5;

	private static final int ACRE = 1;

	private static final int PIECE = 9;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper json;

	private FarmsTestData users;

	private long dealer;

	@BeforeEach
	void createTestData() {
		this.users = new FarmsTestData(this.jdbc);
		deleteAll();
		this.dealer = verifiedDealer();
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from product_photos");
		this.jdbc.update("delete from files");
		this.jdbc.update("delete from product_crop_suitability");
		this.jdbc.update("delete from crops where name_en = 'Test Crop'");
		this.jdbc.update("delete from input_order_items");
		this.jdbc.update("delete from input_orders");
		this.jdbc.update("delete from input_products");
		this.jdbc.update("delete from verification_requests");
		this.users.deleteAll();
	}

	@Test
	void aNewProductWaitsForAReview() {
		MvcTestResult result = create(Map.of("brand", "  Test Brand  "));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().isLenientlyEqualTo("""
				{"name": "Test Spade", "brand": "Test Brand", "description": "A made-up spade.", "categoryId": 4,
				 "category": {"nameEn": "Tools"}, "packageSize": 1, "packageUnitId": 9,
				 "packageUnit": {"nameEn": "Piece"}, "priceLkr": 1500.50, "stockQty": 20, "stockStatus": "IN_STOCK",
				 "status": "PENDING_REVIEW", "version": 0, "photoIds": []}
				""");
	}

	@Test
	void aDealerSeesOnlyTheOwnProducts() {
		create(Map.of("name", "First"));
		create(Map.of("name", "Second"));
		long other = verifiedDealer();

		assertThat(get(MINE, this.dealer)).bodyJson()
			.extractingPath("$[*].name")
			.asArray()
			.containsExactly("Second", "First");
		assertThat(get(MINE, other)).bodyJson().extractingPath("$").asArray().isEmpty();
	}

	@Test
	void onlyVerifiedDealersCanListProducts() {
		long productId = id(create(Map.of()));
		this.jdbc.update("update verification_requests set status = 'REMOVED'");

		assertThat(create(Map.of())).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(change(productId, 0, Map.of())).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(get(MINE, this.dealer)).hasStatusOk();
	}

	@ParameterizedTest
	@CsvSource({ "FARMER", "BUYER", "OFFICER", "ADMIN" })
	void otherRolesAreRefused(String role) {
		assertThat(send(HttpMethod.POST, PRODUCTS, this.dealer, role, product(Map.of())))
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.GET, MINE, this.dealer, role, Map.of())).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void theCategoriesAreTheOnesTheTeamPermits() {
		assertThat(get("/api/inputshop/product-categories", this.dealer)).bodyJson()
			.extractingPath("$[*].name.nameEn")
			.asArray()
			.containsExactly("Seeds", "Fertilizer", "Growing media", "Tools", "Irrigation items");
	}

	@Test
	void aCategoryThatIsNotPermittedIsBlocked() {
		assertRefused(create(Map.of("categoryId", 99)), "categoryId");
		assertThat(this.jdbc.queryForObject("select count(*) from input_products", Integer.class)).isZero();
	}

	@Test
	void wrongValuesAreRefused() {
		assertRefused(create(Map.of("name", "   ")), "name");
		assertRefused(create(Map.of("description", "")), "description");
		assertRefused(create(Map.of("packageSize", 0)), "packageSize");
		assertRefused(create(Map.of("packageSize", 1.5)), "packageSize");
		assertRefused(create(Map.of("packageUnitId", ACRE)), "packageUnitId");
		assertRefused(create(Map.of("priceLkr", 0)), "priceLkr");
		assertRefused(create(Map.of("priceLkr", 10.555)), "priceLkr");
		assertRefused(create(Map.of("stockQty", -1)), "stockQty");
		assertRefused(create(Map.of("stockQty", 0)), "stockQty");
		assertRefused(create(Map.of("stockStatus", "OUT")), "stockQty");
	}

	@Test
	void aProductCanBeOutOfStock() {
		assertThat(create(Map.of("stockQty", 0, "stockStatus", "OUT"))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void aWeightCanHaveDecimals() {
		assertThat(create(Map.of("packageSize", 2.5, "packageUnitId", KILOGRAM))).bodyJson()
			.extractingPath("$.packageSize")
			.isEqualTo(2.5);
	}

	@Test
	void anInactiveUnitIsOnlyForAProductThatHasItAlready() {
		long productId = id(create(Map.of()));
		this.jdbc.update("update units set is_active = false where id = ?", PIECE);
		try {
			assertRefused(create(Map.of()), "packageUnitId");
			assertThat(change(productId, 0, Map.of("name", "New name"))).hasStatusOk();
		}
		finally {
			this.jdbc.update("update units set is_active = true where id = ?", PIECE);
		}
	}

	@Test
	void anApprovedProductStaysApprovedWhenOnlyPriceAndStockChange() {
		long productId = approved();

		MvcTestResult result = change(productId, 0,
				Map.of("priceLkr", 1600, "stockQty", 2, "stockStatus", "LOW", "packageSize", 1.0));

		assertThat(result).bodyJson().isLenientlyEqualTo("""
				{"priceLkr": 1600.00, "stockQty": 2, "stockStatus": "LOW", "status": "ACTIVE", "version": 1}
				""");
		assertThat(reviewed(productId)).isTrue();
	}

	@Test
	void anApprovedProductIsReviewedAgainWhenItsDetailsChange() {
		long productId = approved();

		assertThat(change(productId, 0, Map.of("description", "Something else."))).bodyJson()
			.extractingPath("$.status")
			.isEqualTo("PENDING_REVIEW");
		assertThat(reviewed(productId)).isFalse();
	}

	@Test
	void newPhotosAreReviewedAgain() {
		long productId = approved();

		assertThat(change(productId, 0, Map.of("photoIds", List.of(photo(this.dealer))))).bodyJson()
			.extractingPath("$.status")
			.isEqualTo("PENDING_REVIEW");
	}

	@Test
	void aProductOfAnotherDealerIsNotFound() {
		long productId = id(create(Map.of()));

		assertThat(change(verifiedDealer(), productId, 0, Map.of())).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void anOldVersionIsRefused() {
		long productId = id(create(Map.of()));
		assertThat(change(productId, 0, Map.of("name", "New name"))).hasStatusOk();

		assertThat(change(productId, 0, Map.of("name", "Too late"))).hasStatus(HttpStatus.CONFLICT);
		assertRefused(send(HttpMethod.PUT, PRODUCTS + "/" + productId, this.dealer, "DEALER", product(Map.of())),
				"version");
	}

	@Test
	void photosAreSavedInTheChosenOrderAndCanBeRemoved() {
		long first = photo(this.dealer);
		long second = photo(this.dealer);

		MvcTestResult result = create(Map.of("photoIds", List.of(second, first)));
		assertThat(photoIds(result)).containsExactly(second, first);
		assertThat(photoIds(change(id(result), 0, Map.of("photoIds", List.of(first))))).containsExactly(first);
		assertThat(photoIds(change(id(result), 1, Map.of()))).isEmpty();
	}

	@Test
	void aChangeOfTheDetailsTakesTheCheckedCropsAway() {
		long productId = approved();
		this.jdbc.update("""
				with crop as (insert into crops (name_en, category) values ('Test Crop', 'VEGETABLE') returning id)
				insert into product_crop_suitability (product_id, crop_id, verified_by, source_note)
				select ?, id, ?, 'Test label' from crop
				""", productId, this.dealer);

		assertThat(change(productId, 0, Map.of("priceLkr", 99))).hasStatusOk();
		assertThat(checkedCrops()).isOne();

		assertThat(change(productId, 1, Map.of("priceLkr", 99, "name", "Other Spade"))).hasStatusOk();
		assertThat(checkedCrops()).isZero();
	}

	@Test
	void onlyMyOwnProductPhotosAreTaken() {
		long mine = photo(this.dealer);
		long used = photo(this.dealer);
		assertThat(create(Map.of("photoIds", List.of(used)))).hasStatus(HttpStatus.CREATED);

		assertRefused(create(Map.of("photoIds", List.of(photo(verifiedDealer())))), "photoIds");
		assertRefused(create(Map.of("photoIds", List.of(file(this.dealer, "VERIFICATION_DOCUMENT")))), "photoIds");
		assertRefused(create(Map.of("photoIds", List.of(mine, mine))), "photoIds");
		assertRefused(create(Map.of("photoIds", List.of(used))), "photoIds");
		assertRefused(
				create(Map.of("photoIds", List.of(mine, photo(this.dealer), photo(this.dealer), photo(this.dealer)))),
				"photoIds");
	}

	@Test
	void thePriceAndStockOfAnApprovedProductChangeAtOnce() {
		long productId = approved();

		assertThat(stockAndPrice(productId, 0, 1750.25, 3, "LOW")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				{"name": "Test Spade", "priceLkr": 1750.25, "stockQty": 3, "stockStatus": "LOW", "status": "ACTIVE",
				 "version": 1}
				""");
		assertThat(reviewed(productId)).isTrue();
	}

	@Test
	void aNewPriceSendsARefusedProductToTheReviewAgain() {
		long productId = approved();
		this.jdbc.update("update input_products set status = 'REJECTED'");

		assertThat(stockAndPrice(productId, 0, 10, 3, "LOW")).bodyJson()
			.extractingPath("$.status")
			.isEqualTo("PENDING_REVIEW");
		assertThat(reviewed(productId)).isFalse();
	}

	@Test
	void aNewPriceDoesNotBringAHiddenProductBack() {
		long productId = approved();
		this.jdbc.update("update input_products set status = 'HIDDEN'");

		assertThat(stockAndPrice(productId, 0, 10, 3, "LOW")).bodyJson().extractingPath("$.status").isEqualTo("HIDDEN");
	}

	@Test
	void aNewPriceDoesNotChangeAnOrderThatWasPlaced() {
		long productId = approved();
		long order = this.jdbc.queryForObject(
				"""
						insert into input_orders (buyer_id, dealer_id, kind, total_lkr) values (?, ?, 'ORDER', 3001) returning id
						""",
				Long.class, this.users.farmer(), this.dealer);
		this.jdbc.update("""
				insert into input_order_items (order_id, product_id, quantity, unit_price_lkr) values (?, ?, 2, 1500.50)
				""", order, productId);

		assertThat(stockAndPrice(productId, 0, 9999, 0, "OUT")).hasStatusOk();

		assertThat(get("/api/inputshop/orders/received/" + order, this.dealer)).bodyJson().isLenientlyEqualTo("""
				{"order": {"totalLkr": 3001.00, "items": [{"quantity": 2, "unitPriceLkr": 1500.50}]}}
				""");
	}

	@Test
	void wrongPricesAndStocksAreRefused() {
		long productId = approved();

		assertRefused(stockAndPrice(productId, 0, 0, 3, "LOW"), "priceLkr");
		assertRefused(stockAndPrice(productId, 0, 1.234, 3, "LOW"), "priceLkr");
		assertRefused(stockAndPrice(productId, 0, 10, -1, "LOW"), "stockQty");
		assertRefused(stockAndPrice(productId, 0, 10, 0, "IN_STOCK"), "stockQty");
		assertRefused(stockAndPrice(productId, 0, 10, 3, "OUT"), "stockQty");
		assertRefused(stockAndPrice(productId, 0, 10, 1_000_001, "IN_STOCK"), "stockQty");
	}

	@Test
	void onlyTheVerifiedOwnerWithTheNewestVersionChangesThePrice() {
		long productId = approved();
		assertThat(stockAndPrice(productId, 0, 10, 3, "LOW")).hasStatusOk();

		assertThat(stockAndPrice(productId, 0, 20, 3, "LOW")).hasStatus(HttpStatus.CONFLICT);
		this.jdbc.update("update verification_requests set status = 'REMOVED'");
		assertThat(stockAndPrice(productId, 1, 20, 3, "LOW")).hasStatus(HttpStatus.FORBIDDEN);
	}

	private MvcTestResult stockAndPrice(long productId, int version, Number price, int quantity, String status) {
		return send(HttpMethod.PUT, PRODUCTS + "/" + productId + "/stock-and-price", this.dealer, "DEALER",
				Map.of("priceLkr", price, "stockQty", quantity, "stockStatus", status, "version", version));
	}

	private int checkedCrops() {
		return this.jdbc.queryForObject("select count(*) from product_crop_suitability", Integer.class);
	}

	private long verifiedDealer() {
		long userId = this.users.farmer();
		this.jdbc.update(
				"""
						insert into verification_requests (user_id, role_id, status, decided_at) values (?, 3, 'APPROVED', now())
						""",
				userId);
		return userId;
	}

	private long approved() {
		long productId = id(create(Map.of()));
		this.jdbc.update("update input_products set status = 'ACTIVE', reviewed_by = ?, reviewed_at = now()",
				this.dealer);
		return productId;
	}

	private boolean reviewed(long productId) {
		return this.jdbc.queryForObject(
				"select reviewed_at is not null and reviewed_by is not null from input_products where id = ?",
				Boolean.class, productId);
	}

	private long photo(long owner) {
		return file(owner, "PRODUCT_PHOTO");
	}

	private long file(long owner, String purpose) {
		return this.jdbc.queryForObject("""
				insert into files (owner_id, purpose, content_type, size_bytes, storage_key, scan_status)
				values (?, ?, 'image/jpeg', 10, ?, 'CLEAN') returning id
				""", Long.class, owner, purpose, UUID.randomUUID() + ".jpg");
	}

	/** A right product, with these values in place of its own. */
	private static Map<String, Object> product(Map<String, Object> changes) {
		Map<String, Object> product = new HashMap<>(
				Map.of("categoryId", TOOLS, "name", "Test Spade", "description", "A made-up spade.", "packageSize", 1,
						"packageUnitId", PIECE, "priceLkr", 1500.50, "stockQty", 20, "stockStatus", "IN_STOCK"));
		product.putAll(changes);
		return product;
	}

	private MvcTestResult create(Map<String, Object> changes) {
		return send(HttpMethod.POST, PRODUCTS, this.dealer, "DEALER", product(changes));
	}

	private MvcTestResult change(long productId, int version, Map<String, Object> changes) {
		return change(this.dealer, productId, version, changes);
	}

	private MvcTestResult change(long userId, long productId, int version, Map<String, Object> changes) {
		Map<String, Object> product = product(changes);
		product.put("version", version);
		return send(HttpMethod.PUT, PRODUCTS + "/" + productId, userId, "DEALER", product);
	}

	private MvcTestResult get(String url, long userId) {
		return send(HttpMethod.GET, url, userId, "DEALER", Map.of());
	}

	private MvcTestResult send(HttpMethod method, String url, long userId, String role, Map<String, Object> body) {
		return this.mvc.method(method)
			.uri(url)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(userId, Set.of(role)).value())
			.contentType(MediaType.APPLICATION_JSON)
			.content(this.json.writeValueAsString(body))
			.exchange();
	}

	private static void assertRefused(MvcTestResult result, String field) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo(field);
	}

	private static long id(MvcTestResult result) {
		return ((Number) JsonPath.read(body(result), "$.id")).longValue();
	}

	private static List<Long> photoIds(MvcTestResult result) {
		List<Number> ids = JsonPath.read(body(result), "$.photoIds");
		return ids.stream().map(Number::longValue).toList();
	}

	private static String body(MvcTestResult result) {
		try {
			return result.getResponse().getContentAsString();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
