package lk.agritech.connect.finance;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The costs and income of a farmer between two days (ATC-030). Made-up farmers, crops and
 * amounts only.
 */
@IntegrationTest
@AutoConfigureMockMvc
class MoneySummaryApiTests {

	private static final String AUTUMN = "/api/finance/summary?from=2026-10-01&to=2026-12-31";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private int beans;

	private long me;

	private long myPlot;

	private long older;

	private long newer;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.beans = this.jdbc.queryForObject(
				"insert into crops (name_en, name_si, category) values ('Test Beans', 'බෝංචි', 'VEGETABLE') returning id",
				Integer.class);
		this.me = this.farms.farmer();
		this.myPlot = this.farms.plot(this.farms.farm(this.me, "Hill Farm"), "North Field");
		this.older = cycle(this.myPlot, "2026-08-01");
		this.newer = cycle(this.myPlot, "2026-10-01");
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from farm_income");
		this.jdbc.update("delete from expenses");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void addsUpCostsByKindAndIncomeBySource() {
		cost(this.older, "SEED", "100.50", "2026-10-05");
		cost(this.newer, "SEED", "200", "2026-10-06");
		cost(this.newer, "LABOUR", "1000", "2026-11-01");
		cost(this.newer, "LABOUR", "50.25", "2026-11-02");
		income(this.me, this.older, "SALE", "5000", "2026-10-20");
		income(this.me, null, "OTHER", "300", "2026-12-01");
		income(this.me, null, "SALE", "100", "2026-12-02");

		MvcTestResult summary = get(AUTUMN);

		assertThat(summary).hasStatusOk();
		assertThat(summary).bodyJson().extractingPath("$.from").isEqualTo("2026-10-01");
		assertThat(summary).bodyJson().extractingPath("$.to").isEqualTo("2026-12-31");
		assertThat(summary).bodyJson().extractingPath("$.costTotalLkr").isEqualTo(1350.75);
		assertThat(summary).bodyJson().extractingPath("$.costCount").isEqualTo(4);
		assertThat(summary).bodyJson()
			.extractingPath("$.costs[*].category")
			.asArray()
			.containsExactly("LABOUR", "SEED");
		assertThat(summary).bodyJson().extractingPath("$.costs[*].amountLkr").asArray().containsExactly(1050.25, 300.5);
		assertThat(summary).bodyJson().extractingPath("$.incomeTotalLkr").isEqualTo(5400.0);
		assertThat(summary).bodyJson().extractingPath("$.incomeCount").isEqualTo(3);
		assertThat(summary).bodyJson().extractingPath("$.income[*].source").asArray().containsExactly("SALE", "OTHER");
		assertThat(summary).bodyJson().extractingPath("$.income[*].amountLkr").asArray().containsExactly(5100.0, 300.0);
		assertThat(summary).bodyJson().extractingPath("$.resultLkr").isEqualTo(4049.25);
	}

	@Test
	void givesEachCropARowTheNewestFirstAndMoneyWithoutACropLast() {
		cost(this.older, "SEED", "100", "2026-10-05");
		income(this.me, this.older, "SALE", "80", "2026-10-20");
		cost(this.newer, "WATER", "40", "2026-10-06");
		income(this.me, null, "OTHER", "300", "2026-12-01");

		MvcTestResult summary = get(AUTUMN);

		assertThat(summary).bodyJson()
			.extractingPath("$.crops[*].cropCycleId")
			.asArray()
			.containsExactly((int) this.newer, (int) this.older, null);
		assertThat(summary).bodyJson().extractingPath("$.crops[0].resultLkr").isNull();
		assertThat(summary).bodyJson().extractingPath("$.crops[1].crop.nameSi").isEqualTo("බෝංචි");
		assertThat(summary).bodyJson().extractingPath("$.crops[1].plotName").isEqualTo("North Field");
		assertThat(summary).bodyJson().extractingPath("$.crops[1].plantingDate").isEqualTo("2026-08-01");
		assertThat(summary).bodyJson().extractingPath("$.crops[1].costLkr").isEqualTo(100.0);
		assertThat(summary).bodyJson().extractingPath("$.crops[1].incomeLkr").isEqualTo(80.0);
		assertThat(summary).bodyJson().extractingPath("$.crops[1].resultLkr").isEqualTo(-20.0);
		assertThat(summary).bodyJson().extractingPath("$.crops[2].crop").isNull();
		assertThat(summary).bodyJson().extractingPath("$.crops[2].incomeLkr").isEqualTo(300.0);
	}

	@Test
	void countsTheFirstAndTheLastDayAndNothingOutside() {
		cost(this.older, "SEED", "1", "2026-09-30");
		cost(this.older, "SEED", "10", "2026-10-01");
		cost(this.older, "SEED", "100", "2026-12-31");
		cost(this.older, "SEED", "1000", "2027-01-01");
		income(this.me, null, "SALE", "1", "2026-09-30");
		income(this.me, null, "SALE", "10", "2026-10-01");
		income(this.me, null, "SALE", "100", "2026-12-31");
		income(this.me, null, "SALE", "1000", "2027-01-01");

		MvcTestResult summary = get(AUTUMN);

		assertThat(summary).bodyJson().extractingPath("$.costTotalLkr").isEqualTo(110.0);
		assertThat(summary).bodyJson().extractingPath("$.incomeTotalLkr").isEqualTo(110.0);
	}

	@Test
	void showsOnlyTheChosenCrop() {
		cost(this.older, "SEED", "100", "2026-10-05");
		cost(this.newer, "SEED", "40", "2026-10-06");
		income(this.me, this.newer, "SALE", "500", "2026-11-05");
		income(this.me, null, "OTHER", "300", "2026-12-01");

		MvcTestResult summary = get(AUTUMN + "&cropCycleId=" + this.newer);

		assertThat(summary).bodyJson().extractingPath("$.costTotalLkr").isEqualTo(40.0);
		assertThat(summary).bodyJson().extractingPath("$.incomeTotalLkr").isEqualTo(500.0);
		assertThat(summary).bodyJson().extractingPath("$.crops.length()").isEqualTo(1);
	}

	@Test
	void hasNoResultWhileOneSideIsMissing() {
		assertThat(get(AUTUMN)).bodyJson().extractingPath("$.resultLkr").isNull();
		assertThat(get(AUTUMN)).bodyJson().extractingPath("$.crops").asArray().isEmpty();
		cost(this.older, "SEED", "100", "2026-10-05");
		assertThat(get(AUTUMN)).bodyJson().extractingPath("$.resultLkr").isNull();
		assertThat(get(AUTUMN)).bodyJson().extractingPath("$.incomeTotalLkr").isEqualTo(0);
	}

	@Test
	void aCropOnARemovedPlotStillCounts() {
		cost(this.older, "SEED", "100", "2026-10-05");
		this.jdbc.update("update plots set archived_at = now() where id = ?", this.myPlot);

		assertThat(get(AUTUMN)).bodyJson().extractingPath("$.costTotalLkr").isEqualTo(100.0);
		assertThat(get(AUTUMN)).bodyJson().extractingPath("$.crops[0].plotRemoved").isEqualTo(true);
	}

	@Test
	void neverShowsTheMoneyOfAnotherFarmer() {
		long someoneElse = this.farms.farmer();
		long theirCycle = cycle(this.farms.plot(this.farms.farm(someoneElse, "Their Farm"), "Their Field"),
				"2026-10-01");
		cost(theirCycle, "SEED", "999", "2026-10-05");
		income(someoneElse, theirCycle, "SALE", "999", "2026-10-06");
		income(someoneElse, null, "OTHER", "999", "2026-10-07");

		assertThat(get(AUTUMN)).bodyJson().extractingPath("$.costTotalLkr").isEqualTo(0);
		assertThat(get(AUTUMN)).bodyJson().extractingPath("$.incomeTotalLkr").isEqualTo(0);
		assertThat(get(AUTUMN + "&cropCycleId=" + theirCycle)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(get(AUTUMN + "&cropCycleId=999999")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void aFarmerWithoutCropsStillSeesOtherIncome() {
		this.jdbc.update("delete from crop_cycles");
		income(this.me, null, "OTHER", "300", "2026-12-01");

		assertThat(get(AUTUMN)).bodyJson().extractingPath("$.incomeTotalLkr").isEqualTo(300.0);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "?from=2026-10-01", "?from=2026-10-01&to=soon", "?from=2026-10-02&to=2026-10-01",
			"?from=2020-01-01&to=2026-01-01", "?from=2026-10-01&to=2026-10-02&cropCycleId=0" })
	void refusesDaysAndCropsThatCannotBe(String question) {
		assertThat(get("/api/finance/summary" + question)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	private long cycle(long plotId, String plantingDate) {
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date, status)
				values (?, ?, cast(? as date), cast(? as date) + 90, 'ACTIVE') returning id
				""", Long.class, plotId, this.beans, plantingDate, plantingDate);
	}

	private void cost(long cycleId, String category, String amount, String date) {
		this.jdbc.update("""
				insert into expenses (crop_cycle_id, category, amount_lkr, expense_date)
				values (?, ?, cast(? as numeric), cast(? as date))
				""", cycleId, category, amount, date);
	}

	private void income(long farmerId, Long cycleId, String source, String amount, String date) {
		this.jdbc.update("""
				insert into farm_income (farmer_id, crop_cycle_id, source, amount_lkr, income_date)
				values (?, ?, ?, cast(? as numeric), cast(? as date))
				""", farmerId, cycleId, source, amount, date);
	}

	private MvcTestResult get(String uri) {
		String token = this.issuer.issue(this.me, Set.of("FARMER")).value();
		return this.mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

}
