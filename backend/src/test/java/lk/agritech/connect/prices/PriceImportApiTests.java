package lk.agritech.connect.prices;

import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.LocalDate;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The admin price upload (ATC-051) from the outside: real tokens, the whole security
 * filter chain and a real database. Made-up crops, markets and prices only
 * (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
class PriceImportApiTests {

	private static final String PATH = "/api/admin/prices/imports";

	private static final String REPORT_DATE = "2026-11-10";

	private static final String HEADER = "crop,variety,market,price_type,unit,price_min,price_max,price_avg\n";

	/** Line 2 and 3 are good, line 4 has a market nobody knows. */
	private static final String FILE = HEADER + "Beans,Green,Dambulla DEC,WHOLESALE,KG,360,400,380\n"
			+ "Carrot,,Dambulla DEC,RETAIL,kg,,,250.50\n" + "Beans,,Dambula,WHOLESALE,KG,,,380\n";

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
		int beans = this.data.crop("Beans");
		this.data.variety(beans, "Green");
		this.data.crop("Carrot");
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
			.multipart()
			.file(csv(FILE))
			.param("sourceCode", "HARTI")
			.param("reportDate", REPORT_DATE)
			.exchange();

		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "OFFICER" })
	void onlyAdminsMayUploadPrices(String role) {
		MvcTestResult result = upload(FILE, "HARTI", REPORT_DATE, role);

		assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("FORBIDDEN");
		assertThat(priceCount()).isZero();
	}

	@Test
	void savesTheGoodRowsAndListsTheBadOnes() {
		MvcTestResult result = upload(FILE, "HARTI", REPORT_DATE, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("PARTIAL");
		assertThat(result).bodyJson().extractingPath("$.sourceCode").isEqualTo("HARTI");
		assertThat(result).bodyJson().extractingPath("$.reportDate").isEqualTo(REPORT_DATE);
		assertThat(result).bodyJson().extractingPath("$.rowsImported").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$.rowsRejected").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.errors[0].line").isEqualTo(4);
		assertThat(result).bodyJson().extractingPath("$.errors[0].column").isEqualTo("market");
		assertThat(result).bodyJson().extractingPath("$.errors[0].problem").isEqualTo("UNKNOWN_MARKET");
		assertThat(result).bodyJson()
			.extractingPath("$.errors[0].message")
			.isEqualTo("No market is called 'Dambula'. Use the market name from the market list.");
		assertThat(result).bodyJson().extractingPath("$.errorsNotShown").isEqualTo(0);

		assertThat(priceCount()).isEqualTo(2);
		Map<String, Object> saved = this.jdbc.queryForMap("""
				select mp.price_min_lkr, mp.price_max_lkr, mp.price_avg_lkr, mp.report_date, s.code as source,
				       cv.name as variety, u.code as unit
				from market_prices mp
				    join price_sources s on s.id = mp.source_id
				    join units u on u.id = mp.unit_id
				    left join crop_varieties cv on cv.id = mp.variety_id
				where mp.price_type = 'WHOLESALE'
				""");
		assertThat(saved).containsEntry("variety", "Green")
			.containsEntry("unit", "KG")
			.containsEntry("source", "HARTI")
			.containsEntry("report_date", Date.valueOf(REPORT_DATE));
		assertThat(saved.get("price_avg_lkr")).hasToString("380.00");
	}

	@Test
	void aFileCannotUseDeactivatedCropsVarietiesOrUnits() {
		this.data.deactivateCrop("Carrot");
		this.data.deactivateVariety("Green");
		this.data.deactivateUnit("G");
		String file = HEADER + "Carrot,,Dambulla DEC,WHOLESALE,KG,,,250\n"
				+ "Beans,Green,Dambulla DEC,WHOLESALE,KG,,,380\n" + "Beans,,Dambulla DEC,WHOLESALE,G,,,1\n"
				+ "Beans,,Dambulla DEC,RETAIL,KG,,,400\n";

		MvcTestResult result = upload(file, "HARTI", REPORT_DATE, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.rowsImported").isEqualTo(1);
		assertThat(result).bodyJson()
			.extractingPath("$.errors[*].problem")
			.asArray()
			.containsExactly("UNKNOWN_CROP", "UNKNOWN_VARIETY", "UNKNOWN_UNIT");
		assertThat(priceCount()).isOne();
	}

	@Test
	void keepsARecordOfTheUpload() {
		MvcTestResult result = upload(FILE, "HARTI", REPORT_DATE, "ADMIN");
		long importId = this.jdbc.queryForObject("select id from price_imports", Long.class);

		assertThat(result).bodyJson().extractingPath("$.importId").isEqualTo((int) importId);
		Map<String, Object> record = this.jdbc.queryForMap("select * from price_imports where id = ?", importId);
		assertThat(record).containsEntry("method", "FILE_UPLOAD")
			.containsEntry("status", "PARTIAL")
			.containsEntry("rows_imported", 2)
			.containsEntry("rows_rejected", 1)
			.containsEntry("imported_by", 1L);
		assertThat(record.get("finished_at")).isNotNull();
		assertThat((String) record.get("error_message")).startsWith("Line 4: No market is called 'Dambula'");
		// Every saved price points to this upload
		assertThat(this.jdbc.queryForObject("select count(*) from market_prices where import_id = ?", Long.class,
				importId))
			.isEqualTo(2);
	}

	@Test
	void uploadedPricesShowInThePriceList() {
		upload(FILE, "HARTI", REPORT_DATE, "ADMIN");

		String token = this.issuer.issue(2, Set.of("FARMER")).value();
		MvcTestResult list = this.mvc.get()
			.uri("/api/prices/market-prices")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();

		assertThat(list).hasStatusOk().bodyJson().extractingPath("$.totalItems").isEqualTo(2);
		assertThat(list).bodyJson()
			.extractingPath("$.items[*].crop.nameEn")
			.asArray()
			.containsExactly("Beans", "Carrot");
	}

	@Test
	void theSameReportTwiceAddsNothingTheSecondTime() {
		upload(FILE, "HARTI", REPORT_DATE, "ADMIN");

		MvcTestResult again = upload(FILE, "HARTI", REPORT_DATE, "ADMIN");

		assertThat(again).hasStatus(HttpStatus.CREATED);
		assertThat(again).bodyJson().extractingPath("$.status").isEqualTo("FAILED");
		assertThat(again).bodyJson().extractingPath("$.rowsImported").isEqualTo(0);
		assertThat(again).bodyJson().extractingPath("$.rowsRejected").isEqualTo(3);
		assertThat(again).bodyJson()
			.extractingPath("$.errors[*].problem")
			.asArray()
			.containsExactly("ALREADY_SAVED", "ALREADY_SAVED", "UNKNOWN_MARKET");
		assertThat(priceCount()).isEqualTo(2);
	}

	@Test
	void theSamePricesFromAnotherSourceOrDateAreNewPrices() {
		upload(FILE, "HARTI", REPORT_DATE, "ADMIN");

		assertThat(upload(FILE, "ADMIN_MANUAL", REPORT_DATE, "ADMIN")).bodyJson()
			.extractingPath("$.rowsImported")
			.isEqualTo(2);
		assertThat(upload(FILE, "HARTI", "2026-11-11", "ADMIN")).bodyJson()
			.extractingPath("$.rowsImported")
			.isEqualTo(2);
		assertThat(priceCount()).isEqualTo(6);
	}

	@Test
	void aFileThatCannotBeReadIs400AndSavesNothing() {
		MvcTestResult result = upload("crop,price\nBeans,380\n", "HARTI", REPORT_DATE, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
		assertThat(result).bodyJson()
			.extractingPath("$.detail")
			.asString()
			.startsWith("The first line must be the column names: crop,variety,market");
		assertThat(this.jdbc.queryForObject("select count(*) from price_imports", Long.class)).isZero();
	}

	@Test
	void reportDateInTheFutureIs400() {
		String tomorrow = LocalDate.now().plusDays(2).toString();

		MvcTestResult result = upload(FILE, "HARTI", tomorrow, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("The report date cannot be in the future.");
	}

	@Test
	void unknownSourceIs400() {
		MvcTestResult result = upload(FILE, "SOMEONE", REPORT_DATE, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("Choose a price source from the list, for example HARTI.");
	}

	@Test
	void sourceAndReportDateAreRequired() {
		String token = this.issuer.issue(1, Set.of("ADMIN")).value();

		MvcTestResult noDate = this.mvc.post()
			.uri(PATH)
			.multipart()
			.file(csv(FILE))
			.param("sourceCode", "HARTI")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();
		MvcTestResult noSource = this.mvc.post()
			.uri(PATH)
			.multipart()
			.file(csv(FILE))
			.param("reportDate", REPORT_DATE)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();
		MvcTestResult badDate = upload(FILE, "HARTI", "10/11/2026", "ADMIN");

		assertThat(noDate).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(noSource).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(badDate).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(badDate).bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
		assertThat(priceCount()).isZero();
	}

	@Test
	void theFileIsRequired() {
		String token = this.issuer.issue(1, Set.of("ADMIN")).value();

		MvcTestResult result = this.mvc.post()
			.uri(PATH)
			.multipart()
			.param("sourceCode", "HARTI")
			.param("reportDate", REPORT_DATE)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
	}

	private MvcTestResult upload(String file, String source, String reportDate, String role) {
		String token = this.issuer.issue(1, Set.of(role)).value();
		return this.mvc.post()
			.uri(PATH)
			.multipart()
			.file(csv(file))
			.param("sourceCode", source)
			.param("reportDate", reportDate)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();
	}

	private static MockMultipartFile csv(String text) {
		return new MockMultipartFile("file", "prices.csv", "text/csv", text.getBytes(StandardCharsets.UTF_8));
	}

	private long priceCount() {
		return this.jdbc.queryForObject("select count(*) from market_prices", Long.class);
	}

}
