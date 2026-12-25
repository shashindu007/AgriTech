package lk.agritech.connect.prices;

import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.prices.internal.domain.PriceCorrection;
import lk.agritech.connect.prices.internal.service.PriceAuditTrail;
import lk.agritech.connect.shared.audit.AuditTestRows;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * An admin corrects a saved reference price (ATC-051), from the outside: real tokens, the
 * whole security filter chain and a real database. Made-up crops, markets and prices only
 * (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
class AdminPriceCorrectionApiTests {

	private static final LocalDate REPORT_DATE = LocalDate.of(2026, 11, 10);

	/** The typed-in mistake: 3800 instead of 380. */
	private static final String FIX = """
			{"unit": "KG", "priceMin": 360, "priceMax": 400, "priceAvg": 380,
			 "reason": "Typed 3800 instead of 380 from the HARTI report."}
			""";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	/** The real audit trail, watched, so a test can check what it got or make it fail. */
	@MockitoSpyBean
	private PriceAuditTrail auditTrail;

	private PriceTestData data;

	private long priceId;

	@BeforeEach
	void createTestData() {
		this.data = new PriceTestData(this.jdbc);
		this.data.deleteAll();
		int beans = this.data.crop("Beans");
		int market = this.data.market("Dambulla DEC");
		long importId = this.data.priceImport(REPORT_DATE);
		this.priceId = this.data.price(beans, null, market, importId, "WHOLESALE", REPORT_DATE, "360", "400", "3800");
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void noTokenIs401() {
		MvcTestResult result = this.mvc.patch()
			.uri(path(this.priceId))
			.contentType(MediaType.APPLICATION_JSON)
			.content(FIX)
			.exchange();

		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(savedAverage()).isEqualTo("3800.00");
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "OFFICER" })
	void onlyAdminsMayCorrectPrices(String role) {
		MvcTestResult result = patch(this.priceId, FIX, role);

		assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(savedAverage()).isEqualTo("3800.00");
	}

	@Test
	void correctsThePriceAndReturnsIt() {
		MvcTestResult result = patch(this.priceId, FIX, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.OK);
		assertThat(result).bodyJson().extractingPath("$.id").isEqualTo((int) this.priceId);
		assertThat(result).bodyJson().extractingPath("$.priceAvgLkr").isEqualTo(380.0);
		assertThat(savedAverage()).isEqualTo("380.00");
	}

	@Test
	void recordsWhoChangedWhatAndWhy() {
		patch(this.priceId, FIX, "ADMIN");

		ArgumentCaptor<PriceCorrection> correction = ArgumentCaptor.forClass(PriceCorrection.class);
		verify(this.auditTrail).priceCorrected(correction.capture());
		assertThat(correction.getValue().priceId()).isEqualTo(this.priceId);
		assertThat(correction.getValue().correctedBy()).isEqualTo(1L);
		assertThat(correction.getValue().reason()).isEqualTo("Typed 3800 instead of 380 from the HARTI report.");
		assertThat(new AuditTestRows(this.jdbc).of("market_prices", this.priceId)).singleElement().satisfies((row) -> {
			assertThat(row.actorId()).isEqualTo(correction.getValue().correctedBy());
			assertThat(row.action()).isEqualTo("PRICE_CORRECTED");
			assertThat(row.reason()).isEqualTo("Typed 3800 instead of 380 from the HARTI report.");
			assertThat(row.before()).contains("3800");
			assertThat(row.after()).contains("380").doesNotContain("3800");
		});
		assertThat(correction.getValue().before().avgLkr()).isEqualByComparingTo("3800");
		assertThat(correction.getValue().after().avgLkr()).isEqualByComparingTo("380");
	}

	@Test
	void aCorrectionIsNeverSavedWithoutItsAuditRecord() {
		doThrow(new IllegalStateException("audit store is down")).when(this.auditTrail).priceCorrected(any());

		MvcTestResult result = patch(this.priceId, FIX, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
		assertThat(savedAverage()).isEqualTo("3800.00");
	}

	@Test
	void anUnknownPriceIs404() {
		MvcTestResult result = patch(this.priceId + 1000, FIX, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("NOT_FOUND");
	}

	@Test
	void newPricesGetTheSameChecksAsAFile() {
		MvcTestResult result = patch(this.priceId, """
				{"unit": "ACRE", "priceMin": 400, "priceMax": 360, "reason": "Fix"}
				""", "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("unit");
		assertThat(savedAverage()).isEqualTo("3800.00");
		verify(this.auditTrail, never()).priceCorrected(any());
	}

	@Test
	void aPriceKeepsItsDeactivatedUnit() {
		this.data.deactivateUnit("KG");

		assertThat(patch(this.priceId, FIX, "ADMIN")).hasStatusOk();
		assertThat(savedAverage()).isEqualTo("380.00");
	}

	@Test
	void aPriceCannotBeChangedToADeactivatedUnit() {
		this.data.deactivateUnit("G");

		MvcTestResult result = patch(this.priceId, FIX.replace("KG", "G"), "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("unit");
		assertThat(savedAverage()).isEqualTo("3800.00");
	}

	@Test
	void aPriceMustStayAboveZero() {
		MvcTestResult result = patch(this.priceId, """
				{"unit": "KG", "priceAvg": 0, "reason": "Fix"}
				""", "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("priceAvg");
	}

	@Test
	void aReasonIsNeeded() {
		MvcTestResult result = patch(this.priceId, """
				{"unit": "KG", "priceAvg": 380, "reason": " "}
				""", "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("reason");
	}

	@Test
	void nothingChangedIsNotACorrection() {
		patch(this.priceId, FIX, "ADMIN");

		// The same values again, written a little differently (kg, 360.00)
		MvcTestResult result = patch(this.priceId, """
				{"unit": "kg", "priceMin": 360.00, "priceMax": 400, "priceAvg": 380, "reason": "Again"}
				""", "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("prices");
		verify(this.auditTrail).priceCorrected(any());
	}

	@Test
	void theLastUpdatedTimeMoves() {
		this.jdbc.update("update market_prices set updated_at = now() - interval '1 day' where id = ?", this.priceId);

		patch(this.priceId, FIX, "ADMIN");

		Map<String, Object> row = this.jdbc.queryForMap(
				"select updated_at > now() - interval '1 minute' as fresh from market_prices where id = ?",
				this.priceId);
		assertThat(row).containsEntry("fresh", true);
	}

	private MvcTestResult patch(long id, String json, String role) {
		String token = this.issuer.issue(1, Set.of(role)).value();
		return this.mvc.patch()
			.uri(path(id))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();
	}

	private static String path(long id) {
		return "/api/admin/prices/market-prices/" + id;
	}

	private String savedAverage() {
		return this.jdbc.queryForObject("select price_avg_lkr::text from market_prices where id = ?", String.class,
				this.priceId);
	}

}
