package lk.agritech.connect.prices;

import java.util.Map;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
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
 * An admin types one reference price into the form (ATC-051), from the outside: real
 * tokens, the whole security filter chain and a real database. Made-up crops, markets and
 * prices only (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
class AdminMarketPriceApiTests {

	private static final String PATH = "/api/admin/prices/market-prices";

	private static final String GOOD = """
			{"sourceCode": "harti", "reportDate": "2026-11-10", "crop": "beans", "variety": "Green",
			 "market": "Dambulla DEC", "priceType": "WHOLESALE", "unit": "KG",
			 "priceMin": 360, "priceMax": 400, "priceAvg": 380.5}
			""";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private PriceTestData data;

	@BeforeEach
	void createTestData() {
		this.data = new PriceTestData(this.jdbc);
		this.data.deleteAll();
		this.data.variety(this.data.crop("Beans"), "Green");
		this.data.market("Dambulla DEC");
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void noTokenIs401() {
		MvcTestResult result = this.mvc.post()
			.uri(PATH)
			.contentType(MediaType.APPLICATION_JSON)
			.content(GOOD)
			.exchange();

		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(priceCount()).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "OFFICER" })
	void onlyAdminsMayAddPrices(String role) {
		MvcTestResult result = post(GOOD, role);

		assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("FORBIDDEN");
		assertThat(priceCount()).isZero();
	}

	@Test
	void savesThePriceAndReturnsIt() {
		MvcTestResult result = post(GOOD, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Beans");
		assertThat(result).bodyJson().extractingPath("$.varietyName").isEqualTo("Green");
		assertThat(result).bodyJson().extractingPath("$.market.name").isEqualTo("Dambulla DEC");
		assertThat(result).bodyJson().extractingPath("$.priceType").isEqualTo("WHOLESALE");
		assertThat(result).bodyJson().extractingPath("$.unit.code").isEqualTo("KG");
		assertThat(result).bodyJson().extractingPath("$.priceAvgLkr").isEqualTo(380.5);
		assertThat(result).bodyJson().extractingPath("$.source.code").isEqualTo("HARTI");
		assertThat(result).bodyJson().extractingPath("$.reportDate").isEqualTo("2026-11-10");
		assertThat(priceCount()).isOne();
	}

	@Test
	void keepsARecordAsAManualImport() {
		post(GOOD, "ADMIN");

		Map<String, Object> record = this.jdbc.queryForMap("select * from price_imports");
		assertThat(record).containsEntry("method", "MANUAL")
			.containsEntry("status", "SUCCEEDED")
			.containsEntry("rows_imported", 1)
			.containsEntry("rows_rejected", 0)
			.containsEntry("imported_by", 1L);
		assertThat(record.get("finished_at")).isNotNull();
	}

	@Test
	void listsEachBadFieldAndSavesNothing() {
		MvcTestResult result = post("""
				{"sourceCode": "HARTI", "reportDate": "2026-11-10", "crop": "Bens", "market": "Dambulla DEC",
				 "priceType": "RETAIL", "unit": "ACRE", "priceMin": 0}
				""", "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("crop");
		assertThat(result).bodyJson()
			.extractingPath("$.errors[0].message")
			.isEqualTo("No crop is called 'Bens'. Use the English crop name from the crop list.");
		assertThat(result).bodyJson().extractingPath("$.errors[1].field").isEqualTo("unit");
		assertThat(result).bodyJson().extractingPath("$.errors[2].field").isEqualTo("priceMin");
		assertThat(result).bodyJson().extractingPath("$.errors[2].message").isEqualTo("A price must be above 0.");
		assertThat(priceCount()).isZero();
		assertThat(importCount()).isZero();
	}

	@Test
	void missingFieldsAreListedBeforeAnyLookup() {
		MvcTestResult result = post("""
				{"sourceCode": "HARTI", "reportDate": "2026-11-10", "market": "Dambulla DEC", "unit": "KG",
				 "priceAvg": 380}
				""", "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
		assertThat(result).bodyJson().extractingPath("$.errors.length()").isEqualTo(2);
	}

	@Test
	void anUnknownSourceIsAFieldError() {
		MvcTestResult result = post(GOOD.replace("harti", "NOBODY"), "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("sourceCode");
	}

	@Test
	void theSamePriceTwiceIs409() {
		post(GOOD, "ADMIN");

		MvcTestResult result = post(GOOD, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("CONFLICT");
		assertThat(priceCount()).isOne();
		assertThat(importCount()).isOne();
	}

	@Test
	void formOptionsListEverythingTheFormCanOffer() {
		MvcTestResult result = getFormOptions("ADMIN");

		assertThat(result).hasStatus(HttpStatus.OK);
		assertThat(result).bodyJson().extractingPath("$.sources[0].code").isEqualTo("HARTI");
		assertThat(result).bodyJson().extractingPath("$.sources[1].code").isEqualTo("ADMIN_MANUAL");
		// Beans has no price yet, but the form still offers it
		assertThat(result).bodyJson().extractingPath("$.crops[0].nameEn").isEqualTo("Beans");
		assertThat(result).bodyJson().extractingPath("$.crops[0].varieties[0]").isEqualTo("Green");
		assertThat(result).bodyJson().extractingPath("$.markets[0].name").isEqualTo("Dambulla DEC");
	}

	@Test
	void formOptionsLeaveOutDeactivatedItems() {
		this.data.crop("Test crop");
		this.data.deactivateCrop("Test crop");
		this.data.deactivateVariety("Green");
		this.data.deactivateUnit("G");

		MvcTestResult result = getFormOptions("ADMIN");

		assertThat(result).bodyJson()
			.extractingPath("$.crops[*].nameEn")
			.asArray()
			.contains("Beans")
			.doesNotContain("Test crop");
		assertThat(result).bodyJson().extractingPath("$.crops[0].varieties").asArray().isEmpty();
		assertThat(result).bodyJson().extractingPath("$.units[*].code").asArray().contains("KG").doesNotContain("G");
	}

	@Test
	void formOptionsLeaveOutAreaUnits() {
		MvcTestResult result = getFormOptions("ADMIN");

		assertThat(result).bodyJson().extractingPath("$.units[*].code").asArray().contains("KG").doesNotContain("ACRE");
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "OFFICER" })
	void onlyAdminsMayReadTheFormOptions(String role) {
		assertThat(getFormOptions(role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	private MvcTestResult getFormOptions(String role) {
		String token = this.issuer.issue(1, Set.of(role)).value();
		return this.mvc.get()
			.uri("/api/admin/prices/form-options")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();
	}

	private MvcTestResult post(String json, String role) {
		String token = this.issuer.issue(1, Set.of(role)).value();
		return this.mvc.post()
			.uri(PATH)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();
	}

	private long priceCount() {
		return this.jdbc.queryForObject("select count(*) from market_prices", Long.class);
	}

	private long importCount() {
		return this.jdbc.queryForObject("select count(*) from price_imports", Long.class);
	}

}
