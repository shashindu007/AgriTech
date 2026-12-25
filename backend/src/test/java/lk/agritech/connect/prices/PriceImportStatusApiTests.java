package lk.agritech.connect.prices;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * How the price imports went, for administrators (ATC-094): real tokens, the whole
 * security filter chain and a real database. The imports are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class PriceImportStatusApiTests {

	private static final String PROBLEMS = "/api/admin/prices/imports";

	private static final String LATEST = PROBLEMS + "/latest";

	private static final LocalDate OLD_REPORT = LocalDate.of(2026, 11, 10);

	private static final LocalDate NEW_REPORT = LocalDate.of(2026, 11, 20);

	private static final Instant MORNING = Instant.parse("2026-11-20T03:00:00Z");

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private PriceTestData data;

	@BeforeEach
	@AfterEach
	void removeTestData() {
		this.data = new PriceTestData(this.jdbc);
		this.data.deleteAll();
	}

	@ParameterizedTest
	@ValueSource(strings = { PROBLEMS, LATEST })
	void onlyAdministratorsMayLook(String path) {
		assertThat(this.mvc.get().uri(path).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		for (String role : new String[] { "FARMER", "BUYER", "DEALER", "OFFICER" }) {
			assertThat(get(path, role)).hasStatus(HttpStatus.FORBIDDEN);
		}
	}

	@Test
	void everySourceIsShownAlsoWithoutPrices() {
		MvcTestResult latest = get(LATEST, "ADMIN");
		assertThat(latest).hasStatusOk().bodyJson().extractingPath("$[0].sourceCode").isEqualTo("HARTI");
		assertThat(latest).bodyJson().extractingPath("$[0].updateFrequency").isEqualTo("DAILY");
		assertThat(latest).bodyJson().extractingPath("$[0].reportDate").isNull();
		assertThat(latest).bodyJson().extractingPath("$[0].pricesSaved").isEqualTo(0);
		assertThat(latest).bodyJson().extractingPath("$[0].savedAt").isNull();
		assertThat(latest).bodyJson().extractingPath("$[1].updateFrequency").isNull();

		assertThat(get(PROBLEMS, "ADMIN")).hasStatusOk().bodyJson().extractingPath("$.totalItems").isEqualTo(0);
	}

	@Test
	void theNewestReportCountsWithAllItsPrices() {
		add(NEW_REPORT, "FILE_UPLOAD", "SUCCEEDED", 160, 0, null, MORNING);
		add(NEW_REPORT, "MANUAL", "SUCCEEDED", 1, 0, null, MORNING.plusSeconds(60));
		// An old report that is uploaded later does not make the prices newer
		add(OLD_REPORT, "FILE_UPLOAD", "SUCCEEDED", 30, 0, null, MORNING.plusSeconds(3600));
		// Nothing was saved, so this is not an update
		add(NEW_REPORT.plusDays(1), "FILE_UPLOAD", "FAILED", 0, 5, "Line 2: Test.", MORNING.plusSeconds(7200));

		MvcTestResult latest = get(LATEST, "ADMIN");
		assertThat(latest).bodyJson().extractingPath("$[0].reportDate").isEqualTo(NEW_REPORT.toString());
		assertThat(latest).bodyJson().extractingPath("$[0].pricesSaved").isEqualTo(161);
		assertThat(latest).bodyJson().extractingPath("$[0].savedAt").isEqualTo("2026-11-20T03:01:00Z");
		assertThat(latest).bodyJson().extractingPath("$.length()").isEqualTo(2);
	}

	@Test
	void onlyImportsWithProblemsAreListedNewestFirst() {
		add(OLD_REPORT, "FILE_UPLOAD", "FAILED", 0, 2, "Line 2: No crop.\nLine 3: No market.", MORNING);
		add(NEW_REPORT, "FILE_UPLOAD", "SUCCEEDED", 5, 0, null, MORNING);
		add(NEW_REPORT, "FILE_UPLOAD", "PARTIAL", 4, 1, "Line 6: No unit.", MORNING);

		MvcTestResult first = get(PROBLEMS + "?size=1", "ADMIN");
		assertThat(first).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
		assertThat(first).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
		assertThat(first).bodyJson().extractingPath("$.items.length()").isEqualTo(1);
		assertThat(first).bodyJson().extractingPath("$.items[0].status").isEqualTo("PARTIAL");
		assertThat(first).bodyJson().extractingPath("$.items[0].rowsImported").isEqualTo(4);
		assertThat(first).bodyJson().extractingPath("$.items[0].rowsRejected").isEqualTo(1);

		MvcTestResult second = get(PROBLEMS + "?size=1&page=1", "ADMIN");
		assertThat(second).bodyJson().extractingPath("$.items[0].status").isEqualTo("FAILED");
		assertThat(second).bodyJson().extractingPath("$.items[0].reportDate").isEqualTo(OLD_REPORT.toString());
		assertThat(second).bodyJson().extractingPath("$.items[0].errors[1]").isEqualTo("Line 3: No market.");
	}

	@ParameterizedTest
	@ValueSource(strings = { "?page=-1", "?size=0", "?size=101" })
	void aWrongPageIsRefused(String query) {
		assertThat(get(PROBLEMS + query, "ADMIN")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	private void add(LocalDate reportDate, String method, String status, int imported, int rejected, String errors,
			Instant finishedAt) {
		this.jdbc.update("""
				insert into price_imports (source_id, report_date, method, status, rows_imported, rows_rejected,
				                           error_message, finished_at)
				values (?, ?, ?, ?, ?, ?, ?, ?)
				""", PriceTestData.HARTI, reportDate, method, status, imported, rejected, errors,
				Timestamp.from(finishedAt));
	}

	private MvcTestResult get(String path, String role) {
		String token = this.issuer.issue(1L, Set.of(role)).value();
		return this.mvc.get().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

}
