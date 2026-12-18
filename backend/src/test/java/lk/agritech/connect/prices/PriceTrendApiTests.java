package lk.agritech.connect.prices;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The price trend API (ATC-049) from the outside: real tokens, the whole security filter
 * chain and a real database. Made-up prices only.
 */
@IntegrationTest
@AutoConfigureMockMvc
class PriceTrendApiTests {

	private static final String PATH = "/api/prices/market-prices/trend";

	private static final LocalDate NOV_8 = LocalDate.of(2026, 11, 8);

	private static final short ADMIN_MANUAL = 2;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private PriceTestData data;

	private int beans;

	private int dambulla;

	@BeforeEach
	void createTestData() {
		this.data = new PriceTestData(this.jdbc);
		this.data.deleteAll();
		this.beans = this.data.crop("Beans");
		this.dambulla = this.data.market("Dambulla DEC");
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void noTokenIs401() {
		MvcTestResult result = this.mvc.get().uri(beansPath()).exchange();

		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void roleWithoutAccessIs403() {
		MvcTestResult result = get(beansPath(), "OFFICER");

		assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("FORBIDDEN");
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "ADMIN" })
	void farmersBuyersAndAdminsCanSeeTheTrend(String role) {
		assertThat(get(beansPath(), role)).hasStatusOk();
	}

	@Test
	void cropMarketAndPriceTypeAreNeeded() {
		MvcTestResult result = get(PATH, "FARMER");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
		assertThat(result).bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.containsExactlyInAnyOrder("cropId", "marketId", "priceType");
	}

	@Test
	void wrongPriceTypeIs400() {
		MvcTestResult result = get(PATH + "?cropId=1&marketId=1&priceType=LIVE", "FARMER");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
	}

	@Test
	void datesTheWrongWayRoundAre400() {
		MvcTestResult result = get(beansPath() + "&from=2026-11-10&to=2026-11-01", "FARMER");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
	}

	@Test
	void noPricesGivesNoLines() {
		MvcTestResult result = get(beansPath(), "FARMER");

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.series").asArray().isEmpty();
		assertThat(result).bodyJson().extractingPath("$.minimumPoints").isEqualTo(3);
	}

	@Test
	void historyIsOldestFirstWithUnitSourceAndGaps() {
		addWholesale(NOV_8, "340.00");
		addWholesale(NOV_8.plusDays(1), "350.00");
		// 9 days without a report: longer than a daily source allows
		addWholesale(NOV_8.plusDays(10), "380.00");

		MvcTestResult result = get(beansPath(), "FARMER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.from").isEqualTo("2026-05-23");
		assertThat(result).bodyJson().extractingPath("$.to").isEqualTo("2026-11-18");
		assertThat(result).bodyJson().extractingPath("$.series").asArray().hasSize(1);
		assertThat(result).bodyJson().extractingPath("$.series[0].enoughHistory").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$.series[0].unit.code").isEqualTo("KG");
		assertThat(result).bodyJson().extractingPath("$.series[0].source.code").isEqualTo("HARTI");
		assertThat(result).bodyJson().extractingPath("$.series[0].source.updateFrequency").isEqualTo("DAILY");
		assertThat(result).bodyJson()
			.extractingPath("$.series[0].points[*].reportDate")
			.asArray()
			.containsExactly("2026-11-08", "2026-11-09", "2026-11-18");
		assertThat(result).bodyJson()
			.extractingPath("$.series[0].points[*].priceAvgLkr")
			.asArray()
			.containsExactly(340.0, 350.0, 380.0);
		assertThat(result).bodyJson()
			.extractingPath("$.series[0].points[*].afterGap")
			.asArray()
			.containsExactly(false, false, true);
	}

	@Test
	void twoPricesAreNotEnoughHistory() {
		addWholesale(NOV_8, "340.00");
		addWholesale(NOV_8.plusDays(1), "350.00");

		MvcTestResult result = get(beansPath(), "FARMER");

		assertThat(result).bodyJson().extractingPath("$.series[0].enoughHistory").isEqualTo(false);
	}

	@Test
	void otherPriceTypesMarketsAndCropsStayOut() {
		addWholesale(NOV_8, "340.00");
		long report = this.data.priceImport(NOV_8);
		int carrot = this.data.crop("Carrot");
		int meegoda = this.data.market("Meegoda DEC");
		this.data.price(this.beans, null, this.dambulla, report, "RETAIL", NOV_8, null, null, "450.00");
		this.data.price(this.beans, null, meegoda, report, "WHOLESALE", NOV_8, null, null, "330.00");
		this.data.price(carrot, null, this.dambulla, report, "WHOLESALE", NOV_8, null, null, "200.00");

		MvcTestResult result = get(beansPath(), "FARMER");

		assertThat(result).bodyJson()
			.extractingPath("$.series[*].points[*].priceAvgLkr")
			.asArray()
			.containsExactly(340.0);
	}

	@Test
	void eachVarietyAndSourceIsItsOwnLine() {
		addWholesale(NOV_8, "340.00");
		int green = this.data.variety(this.beans, "Green");
		long report = this.data.priceImport(NOV_8);
		this.data.price(this.beans, green, this.dambulla, report, "WHOLESALE", NOV_8, null, null, "390.00");
		this.jdbc.update("""
				insert into market_prices (crop_id, market_id, source_id, import_id, price_type, unit_id,
				                           price_avg_lkr, report_date)
				values (?, ?, ?, ?, 'WHOLESALE', ?, 355.00, ?)
				""", this.beans, this.dambulla, ADMIN_MANUAL, report, PriceTestData.KG, NOV_8);

		MvcTestResult result = get(beansPath(), "FARMER");

		assertThat(result).bodyJson().extractingPath("$.series").asArray().hasSize(3);
		assertThat(result).bodyJson()
			.extractingPath("$.series[*].source.code")
			.asArray()
			.containsExactlyInAnyOrder("HARTI", "HARTI", "ADMIN_MANUAL");
		assertThat(result).bodyJson()
			.extractingPath("$.series[*].varietyName")
			.asArray()
			.containsExactlyInAnyOrder("Green", null, null);
	}

	@Test
	void fromAndToLimitTheHistory() {
		addWholesale(NOV_8, "340.00");
		addWholesale(NOV_8.plusDays(1), "350.00");
		addWholesale(NOV_8.plusDays(2), "360.00");

		MvcTestResult result = get(beansPath() + "&from=2026-11-09&to=2026-11-09", "FARMER");

		assertThat(result).bodyJson()
			.extractingPath("$.series[0].points[*].reportDate")
			.asArray()
			.containsExactly("2026-11-09");
	}

	private String beansPath() {
		return PATH + "?cropId=" + this.beans + "&marketId=" + this.dambulla + "&priceType=WHOLESALE";
	}

	private void addWholesale(LocalDate date, String avg) {
		long report = this.data.priceImport(date);
		this.data.price(this.beans, null, this.dambulla, report, "WHOLESALE", date, null, null, avg);
	}

	private MvcTestResult get(String uri, String role) {
		String token = this.issuer.issue(1, Set.of(role)).value();
		return this.mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

}
