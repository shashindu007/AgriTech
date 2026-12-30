package lk.agritech.connect.inputshop;

import java.nio.charset.StandardCharsets;
import java.util.List;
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
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Farmers search the supplies of dealers (ATC-080): real tokens, the whole security
 * filter chain and a real database. All products, dealers and prices are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ProductSearchApiTests {

	private static final String PATH = "/api/inputshop/products";

	private static final int SEEDS = 1;

	private static final int TOOLS = 4;

	private static final int COLOMBO = 1;

	private static final int KANDY = 4;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData users;

	private long farmer;

	private long colomboDealer;

	private long kandyDealer;

	private int beans;

	private long seeds;

	private long spade;

	private long rake;

	@BeforeEach
	void createTestData() {
		this.users = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.users.farmer();
		this.colomboDealer = dealer("Test Agro", COLOMBO);
		this.kandyDealer = dealer("Test Supplies", KANDY);
		this.beans = crop("Test Crop Beans");
		this.seeds = product(this.colomboDealer, SEEDS, "Test Seeds", "250.00", "IN_STOCK");
		this.spade = product(this.colomboDealer, TOOLS, "Test Spade", "1500.50", "LOW");
		this.rake = product(this.kandyDealer, TOOLS, "Test Rake", "900.00", "OUT");
		suits(this.seeds, this.beans);
	}

	@AfterEach
	void deleteAll() {
		for (String table : List.of("product_crop_suitability", "product_photos", "files", "input_products",
				"dealer_shops", "verification_requests", "dealer_profiles")) {
			this.jdbc.update("delete from " + table);
		}
		this.jdbc.update("delete from crops where name_en like 'Test Crop%'");
		this.users.deleteAll();
	}

	@Test
	void withoutFiltersEverythingIsShownAndWhatIsOutOfStockComesLast() {
		// Approved last, but nothing is left
		this.jdbc.update("update input_products set reviewed_at = now() + interval '1 day' where id = ?", this.rake);

		MvcTestResult result = search("");

		assertThat(result).hasStatusOk();
		assertThat(names(result)).containsExactly("Test Spade", "Test Seeds", "Test Rake");
		assertThat(result).bodyJson().isLenientlyEqualTo("""
				{"page": 0, "size": 20, "totalItems": 3, "totalPages": 1}
				""");
	}

	@Test
	void aFarmerSeesTheProductAndItsDealer() {
		assertThat(search("?categoryId=1")).bodyJson().isLenientlyEqualTo("""
				{"items": [{
				  "name": "Test Seeds", "brand": null, "description": "A made-up product.",
				  "category": {"nameEn": "Seeds"}, "packageSize": 1, "packageUnit": {"nameEn": "Piece"},
				  "priceLkr": 250.00, "stockStatus": "IN_STOCK", "photoUrl": null,
				  "suitableCrops": [{"nameEn": "Test Crop Beans"}],
				  "dealer": {"businessName": "Test Agro", "district": {"nameEn": "Colombo"}, "hasShop": false}}]}
				""");
	}

	@Test
	void theStockCountAndPrivateDetailsOfTheDealerAreNotSent() {
		assertThat(search("")).bodyText().doesNotContain("stockQty", "TEST-1", "+94110000000", "@example.com");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			categoryId=4                              | Test Spade,Test Rake
			districtId=4                              | Test Rake
			minPrice=900                              | Test Spade,Test Rake
			maxPrice=900                              | Test Seeds,Test Rake
			minPrice=250.01&maxPrice=1500.49          | Test Rake
			inStock=true                              | Test Spade,Test Seeds
			categoryId=4&districtId=1&inStock=true    | Test Spade
			categoryId=1&districtId=4                 | ''
			minPrice=2000&maxPrice=1000               | ''
			categoryId=99                             | ''
			districtId=25                             | ''
			""")
	void everyFilterMustMatch(String filters, String expected) {
		MvcTestResult result = search("?" + filters);

		assertThat(result).hasStatusOk();
		assertThat(names(result)).containsExactly(expected.isEmpty() ? new Object[0] : (Object[]) expected.split(","));
	}

	@Test
	void theCropFilterFindsOnlyWhatWasCheckedForThatCrop() {
		int other = crop("Test Crop Tomato");

		assertThat(names(search("?cropId=" + this.beans))).containsExactly("Test Seeds");
		assertThat(names(search("?cropId=" + this.beans + "&categoryId=4"))).isEmpty();
		assertThat(names(search("?cropId=" + other))).isEmpty();
	}

	@Test
	void aProductNobodyCheckedForACropSaysNothingAboutCrops() {
		assertThat(search("?categoryId=4")).bodyJson().extractingPath("$.items[0].suitableCrops").asArray().isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "PENDING_REVIEW", "REJECTED", "HIDDEN" })
	void onlyApprovedProductsAreShown(String status) {
		this.jdbc.update("update input_products set status = ? where id = ?", status, this.seeds);

		assertThat(names(search(""))).containsExactly("Test Spade", "Test Rake");
		assertThat(options()).bodyJson().extractingPath("$.crops").asArray().isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "update verification_requests set status = 'REMOVED' where user_id = ?",
			"update users set status = 'SUSPENDED' where id = ?" })
	void productsOfADealerWhoLostTheApprovalDisappear(String change) {
		this.jdbc.update(change, this.colomboDealer);

		assertThat(names(search(""))).containsExactly("Test Rake");
		assertThat(options()).bodyJson().extractingPath("$.districts[*].nameEn").asArray().containsExactly("Kandy");
	}

	@Test
	void withoutAnyVisibleDealerTheAnswerIsEmpty() {
		this.jdbc.update("update verification_requests set status = 'REMOVED'");

		assertThat(search("")).bodyJson().isLenientlyEqualTo("""
				{"items": [], "totalItems": 0, "totalPages": 0}
				""");
		assertThat(options()).bodyJson().isStrictlyEqualTo("""
				{"categories": [], "crops": [], "districts": []}
				""");
	}

	@Test
	void theFiltersOfferOnlyWhatCanBeFound() {
		crop("Test Crop Tomato");

		MvcTestResult result = options();

		assertThat(result).bodyJson()
			.extractingPath("$.categories[*].nameEn")
			.asArray()
			.containsExactly("Seeds", "Tools");
		assertThat(result).bodyJson().extractingPath("$.crops[*].nameEn").asArray().containsExactly("Test Crop Beans");
		assertThat(result).bodyJson()
			.extractingPath("$.districts[*].nameEn")
			.asArray()
			.containsExactlyInAnyOrder("Colombo", "Kandy");
	}

	@Test
	void theShopAndTheFirstPhotoCanBeOpened() {
		this.jdbc.update("""
				insert into dealer_shops (dealer_id, address, contact_phone)
				values (?, '12 Test Street', '+94110000000')
				""", this.colomboDealer);
		photo(this.seeds, 1);
		String first = photo(this.seeds, 0);

		MvcTestResult result = search("?categoryId=1");

		assertThat(result).bodyJson().extractingPath("$.items[0].dealer.hasShop").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$.items[0].photoUrl").asString().contains(first);
	}

	@Test
	void theResultsComeInPages() {
		MvcTestResult second = search("?size=2&page=1");

		assertThat(names(second)).containsExactly("Test Rake");
		assertThat(second).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
	}

	@ParameterizedTest
	@ValueSource(strings = { "categoryId=0", "cropId=-1", "districtId=0", "minPrice=0", "maxPrice=1.234", "size=101",
			"page=-1", "minPrice=abc", "inStock=maybe" })
	void aWrongValueIsRefused(String filter) {
		assertThat(search("?" + filter)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void onlyFarmersAndAdministratorsSearch() {
		assertThat(get(PATH, "ADMIN")).hasStatusOk();
		for (String role : List.of("BUYER", "DEALER", "OFFICER")) {
			assertThat(get(PATH, role)).hasStatus(HttpStatus.FORBIDDEN);
			assertThat(get(PATH + "/filter-options", role)).hasStatus(HttpStatus.FORBIDDEN);
		}
		assertThat(this.mvc.get().uri(PATH).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void theDetailsHaveTheProductItsPhotosAndTheShop() {
		this.jdbc.update("""
				insert into dealer_shops (dealer_id, address, contact_phone, opening_hours)
				values (?, '12 Test Street', '+94110000000', 'Every day')
				""", this.colomboDealer);
		String second = photo(this.seeds, 1);
		String first = photo(this.seeds, 0);

		MvcTestResult result = get(PATH + "/" + this.seeds, "FARMER");

		assertThat(result).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				{"product": {
				   "name": "Test Seeds", "description": "A made-up product.", "packageSize": 1,
				   "packageUnit": {"nameEn": "Piece"}, "priceLkr": 250.00, "stockStatus": "IN_STOCK",
				   "suitableCrops": [{"nameEn": "Test Crop Beans"}],
				   "dealer": {"businessName": "Test Agro", "district": {"nameEn": "Colombo"}, "hasShop": true}},
				 "shop": {"address": "12 Test Street", "phone": "+94110000000", "openingHours": "Every day"}}
				""");
		List<String> photos = JsonPath.read(body(result), "$.photoUrls");
		assertThat(photos).hasSize(2);
		assertThat(photos.get(0)).contains(first);
		assertThat(photos.get(1)).contains(second);
		assertThat(result).bodyText().doesNotContain("stockQty", "TEST-1", "@example.com");
	}

	@Test
	void withoutPhotosAndAShopTheDetailsAreStillThere() {
		assertThat(get(PATH + "/" + this.rake, "ADMIN")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				{"product": {"name": "Test Rake", "stockStatus": "OUT"}, "photoUrls": [], "shop": null}
				""");
	}

	@ParameterizedTest
	@ValueSource(strings = { "PENDING_REVIEW", "REJECTED", "HIDDEN" })
	void aProductThatIsNotApprovedHasNoDetails(String status) {
		this.jdbc.update("update input_products set status = ? where id = ?", status, this.seeds);

		assertThat(get(PATH + "/" + this.seeds, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void withoutTheApprovalOfTheDealerThereAreNoDetails() {
		this.jdbc.update("update users set status = 'SUSPENDED' where id = ?", this.colomboDealer);
		assertThat(get(PATH + "/" + this.seeds, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);

		this.jdbc.update("update verification_requests set status = 'REMOVED'");
		assertThat(get(PATH + "/" + this.rake, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void onlyFarmersAndAdministratorsSeeTheDetails() {
		for (String role : List.of("BUYER", "DEALER", "OFFICER")) {
			assertThat(get(PATH + "/" + this.seeds, role)).hasStatus(HttpStatus.FORBIDDEN);
		}
		assertThat(get(PATH + "/x", "FARMER")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	private MvcTestResult search(String question) {
		return get(PATH + question, "FARMER");
	}

	private MvcTestResult options() {
		return get(PATH + "/filter-options", "FARMER");
	}

	private MvcTestResult get(String url, String role) {
		return this.mvc.get()
			.uri(url)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(this.farmer, Set.of(role)).value())
			.exchange();
	}

	private static List<Object> names(MvcTestResult result) {
		return JsonPath.read(body(result), "$.items[*].name");
	}

	private static String body(MvcTestResult result) {
		return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
	}

	private long dealer(String business, int districtId) {
		long userId = this.users.farmer();
		this.jdbc.update("""
				insert into dealer_profiles (user_id, business_name, registration_number, district_id, contact_phone)
				values (?, ?, 'TEST-1' || ?, ?, '+94110000000')
				""", userId, business, String.valueOf(userId), districtId);
		this.jdbc.update("""
				insert into verification_requests (user_id, role_id, status, decided_at)
				values (?, 3, 'APPROVED', now())
				""", userId);
		return userId;
	}

	/** An approved product. A later one was approved later. */
	private long product(long dealerId, int categoryId, String name, String price, String stockStatus) {
		return this.jdbc.queryForObject("""
				insert into input_products (dealer_id, category_id, name, description, package_size, package_unit_id,
				                            price_lkr, stock_qty, stock_status, status, reviewed_at)
				values (?, ?, ?, 'A made-up product.', 1, 9, cast(? as numeric), ?, ?, 'ACTIVE', now())
				returning id
				""", Long.class, dealerId, categoryId, name, price, "OUT".equals(stockStatus) ? 0 : 7, stockStatus);
	}

	private int crop(String name) {
		return this.jdbc.queryForObject("insert into crops (name_en, category) values (?, 'VEGETABLE') returning id",
				Integer.class, name);
	}

	private void suits(long productId, int cropId) {
		this.jdbc.update("""
				insert into product_crop_suitability (product_id, crop_id, verified_by, source_note)
				values (?, ?, ?, 'Test label')
				""", productId, cropId, this.farmer);
	}

	/** Returns the name of the saved file. */
	private String photo(long productId, int order) {
		String key = UUID.randomUUID() + ".jpg";
		this.jdbc.update("""
				with file as (
				    insert into files (owner_id, purpose, content_type, size_bytes, storage_key, scan_status)
				    values (?, 'PRODUCT_PHOTO', 'image/jpeg', 10, ?, 'CLEAN') returning id)
				insert into product_photos (product_id, file_id, sort_order) select ?, id, ? from file
				""", this.colomboDealer, key, productId, order);
		return key;
	}

}
