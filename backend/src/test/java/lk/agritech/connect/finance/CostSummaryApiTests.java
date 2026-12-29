package lk.agritech.connect.finance;

import java.util.List;
import java.util.Map;
import java.util.Set;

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
 * Expense totals and the estimated result of a crop cycle (ATC-026, ATC-028). Made-up
 * farmers, crops and costs only.
 */
@IntegrationTest
@AutoConfigureMockMvc
class CostSummaryApiTests {

	private static final String CYCLES = "/api/finance/cycles";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long me;

	private int beans;

	private long myPlot;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.beans = this.jdbc.queryForObject(
				"insert into crops (name_en, name_si, category) values ('Test Beans', 'බෝංචි', 'VEGETABLE') returning id",
				Integer.class);
		this.me = this.farms.farmer();
		this.myPlot = this.farms.plot(this.farms.farm(this.me, "Hill Farm"), "North Field");
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from farm_income");
		this.jdbc.update("delete from input_usages");
		this.jdbc.update("delete from expenses");
		this.jdbc.update("delete from farm_activities");
		this.jdbc.update("delete from harvests");
		this.jdbc.update("delete from crop_stage_changes");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void addsUpTheCostsByKindLargestFirst() {
		long cycle = cycle(this.myPlot, "2026-12-01", "ACTIVE");
		cost(cycle, "SEED", "1500.50", "2026-12-02");
		cost(cycle, "LABOUR", "4000", "2026-12-05");
		cost(cycle, "SEED", "499.50", "2026-12-10");
		cost(cycle, "WATER", "250", "2026-12-08");

		MvcTestResult summary = get(CYCLES + "/" + cycle + "/summary");

		assertThat(summary).hasStatusOk();
		assertThat(summary).bodyJson().extractingPath("$.cropCycleId").isEqualTo((int) cycle);
		assertThat(summary).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
		assertThat(summary).bodyJson().extractingPath("$.crop.nameSi").isEqualTo("බෝංචි");
		assertThat(summary).bodyJson().extractingPath("$.plotName").isEqualTo("North Field");
		assertThat(summary).bodyJson().extractingPath("$.totalLkr").isEqualTo(6250.0);
		assertThat(summary).bodyJson().extractingPath("$.expenseCount").isEqualTo(4);
		assertThat(summary).bodyJson().extractingPath("$.categories.length()").isEqualTo(3);
		assertThat(summary).bodyJson().extractingPath("$.categories[0].category").isEqualTo("LABOUR");
		assertThat(summary).bodyJson().extractingPath("$.categories[0].amountLkr").isEqualTo(4000.0);
		assertThat(summary).bodyJson().extractingPath("$.categories[1].category").isEqualTo("SEED");
		assertThat(summary).bodyJson().extractingPath("$.categories[1].amountLkr").isEqualTo(2000.0);
		assertThat(summary).bodyJson().extractingPath("$.categories[2].category").isEqualTo("WATER");
		assertThat(summary).bodyJson().extractingPath("$.firstExpenseDate").isEqualTo("2026-12-02");
		assertThat(summary).bodyJson().extractingPath("$.lastExpenseDate").isEqualTo("2026-12-10");
	}

	@Test
	void aNewCostIsInTheTotalAtOnce() {
		long cycle = cycle(this.myPlot, "2026-12-01", "ACTIVE");
		cost(cycle, "SEED", "100", "2026-12-02");
		assertThat(get(CYCLES + "/" + cycle + "/summary")).bodyJson().extractingPath("$.totalLkr").isEqualTo(100.0);

		cost(cycle, "FERTILIZER", "50.25", "2026-12-03");

		assertThat(get(CYCLES + "/" + cycle + "/summary")).bodyJson().extractingPath("$.totalLkr").isEqualTo(150.25);
	}

	@Test
	void aCropWithoutCostsHasZero() {
		long cycle = cycle(this.myPlot, "2026-12-01", "ACTIVE");

		MvcTestResult summary = get(CYCLES + "/" + cycle + "/summary");

		assertThat(summary).bodyJson().extractingPath("$.totalLkr").isEqualTo(0.0);
		assertThat(summary).bodyJson().extractingPath("$.expenseCount").isEqualTo(0);
		assertThat(summary).bodyJson().extractingPath("$.categories").asArray().isEmpty();
		assertThat(summary).bodyJson().extractingPath("$.lastExpenseDate").isNull();
	}

	/**
	 * Two costs and two incomes, so a join that repeats rows would give a wrong number.
	 */
	@ParameterizedTest
	@CsvSource({ "5000.50, 4000.50", "500, -500", "1000, 0" })
	void theResultIsIncomeMinusCosts(String secondIncome, double result) {
		long cycle = cycle(this.myPlot, "2026-06-01", "COMPLETED");
		cost(cycle, "SEED", "1500", "2026-06-02");
		cost(cycle, "LABOUR", "500", "2026-06-05");
		income(cycle, "1000");
		income(cycle, secondIncome);

		assertThat(get(CYCLES + "/" + cycle + "/summary")).bodyJson().extractingPath("$.resultLkr").isEqualTo(result);
		assertThat(get(CYCLES)).bodyJson().extractingPath("$[0].resultLkr").isEqualTo(result);
	}

	@Test
	void thereIsNoResultWhileCostsOrIncomeAreMissing() {
		long nothing = cycle(this.myPlot, "2026-01-01", "COMPLETED");
		long onlyCosts = cycle(this.myPlot, "2026-03-01", "COMPLETED");
		cost(onlyCosts, "SEED", "300", "2026-03-02");
		long onlyIncome = cycle(this.myPlot, "2026-06-01", "COMPLETED");
		income(onlyIncome, "900");

		for (long cycle : new long[] { nothing, onlyCosts, onlyIncome }) {
			assertThat(get(CYCLES + "/" + cycle + "/summary")).bodyJson().extractingPath("$.resultLkr").isNull();
		}
	}

	@Test
	void incomeWithoutACropIsInNoResult() {
		long cycle = cycle(this.myPlot, "2026-06-01", "COMPLETED");
		cost(cycle, "SEED", "300", "2026-06-02");
		income(cycle, "900");
		income(null, "5000");

		assertThat(get(CYCLES + "/" + cycle + "/summary")).bodyJson().extractingPath("$.resultLkr").isEqualTo(600.0);
	}

	/** Unit 5 is kilogram, 7 is tonne and 9 is piece. */
	@Test
	void harvestsAreAddedUpInTheUnitOfTheExpectedHarvest() {
		long cycle = cycle(this.myPlot, "2026-06-01", "ACTIVE");
		expect(cycle, "1500", 5);
		cost(cycle, "SEED", "100", "2026-06-02");
		cost(cycle, "WATER", "100", "2026-06-02");
		harvest(cycle, "400.5", 5, "20.5");
		harvest(cycle, "1", 7, null);

		for (MvcTestResult result : List.of(get(CYCLES + "/" + cycle + "/summary"), get(CYCLES))) {
			String root = result.getRequest().getRequestURI().endsWith("summary") ? "$.harvest" : "$[0].harvest";
			assertThat(result).bodyJson().extractingPath(root + ".state").isEqualTo("COMPARED");
			assertThat(result).bodyJson().extractingPath(root + ".expected").isEqualTo(1500.0);
			assertThat(result).bodyJson().extractingPath(root + ".unit.nameEn").isEqualTo("Kilogram");
			assertThat(result).bodyJson().extractingPath(root + ".harvested").isEqualTo(1400.5);
			assertThat(result).bodyJson().extractingPath(root + ".lost").isEqualTo(20.5);
			assertThat(result).bodyJson().extractingPath(root + ".difference").isEqualTo(-99.5);
		}
	}

	@Test
	void harvestsAreNotComparedWhenSomethingIsMissing() {
		long noPlan = cycle(this.myPlot, "2026-01-01", "COMPLETED");
		harvest(noPlan, "10", 5, null);
		long noHarvest = cycle(this.myPlot, "2026-02-01", "COMPLETED");
		expect(noHarvest, "10", 5);
		long otherUnit = cycle(this.myPlot, "2026-03-01", "COMPLETED");
		expect(otherUnit, "10", 5);
		harvest(otherUnit, "8", 5, null);
		harvest(otherUnit, "30", 9, null);

		Map.of(noPlan, "NO_EXPECTATION", noHarvest, "NO_HARVEST", otherUnit, "DIFFERENT_UNITS")
			.forEach((cycle, state) -> {
				MvcTestResult summary = get(CYCLES + "/" + cycle + "/summary");
				assertThat(summary).bodyJson().extractingPath("$.harvest.state").isEqualTo(state);
				assertThat(summary).bodyJson().extractingPath("$.harvest.harvested").isNull();
				assertThat(summary).bodyJson().extractingPath("$.harvest.difference").isNull();
			});
	}

	@Test
	void listsMyCropsGrowingFirstThenTheNewest() {
		long old = cycle(this.myPlot, "2026-06-01", "COMPLETED");
		long newer = cycle(this.myPlot, "2026-09-01", "ABANDONED");
		long growing = cycle(this.myPlot, "2026-01-01", "ACTIVE");
		cost(old, "SEED", "300", "2026-06-02");

		MvcTestResult list = get(CYCLES);

		assertThat(list).hasStatusOk();
		assertThat(list).bodyJson()
			.extractingPath("$[*].cropCycleId")
			.asArray()
			.containsExactly((int) growing, (int) newer, (int) old);
		assertThat(list).bodyJson().extractingPath("$[2].totalLkr").isEqualTo(300.0);
	}

	@Test
	void anOldCropOnARemovedPlotStillCounts() {
		long cycle = cycle(this.myPlot, "2026-06-01", "COMPLETED");
		cost(cycle, "TRANSPORT", "800", "2026-06-20");
		this.jdbc.update("update plots set archived_at = now() where id = ?", this.myPlot);

		MvcTestResult summary = get(CYCLES + "/" + cycle + "/summary");

		assertThat(summary).hasStatusOk();
		assertThat(summary).bodyJson().extractingPath("$.plotRemoved").isEqualTo(true);
		assertThat(summary).bodyJson().extractingPath("$.totalLkr").isEqualTo(800.0);
	}

	@Test
	void theCropsOfAnotherFarmerAreNotFoundAndNotListed() {
		long someoneElse = this.farms.farmer();
		long theirPlot = this.farms.plot(this.farms.farm(someoneElse, "Their Farm"), "Their Field");
		long theirCycle = cycle(theirPlot, "2026-12-01", "ACTIVE");
		cost(theirCycle, "SEED", "999", "2026-12-02");

		assertThat(get(CYCLES + "/" + theirCycle + "/summary")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(get(CYCLES + "/999999/summary")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(get(CYCLES)).bodyJson().extractingPath("$").asArray().isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersSeeCosts(String role) {
		long cycle = cycle(this.myPlot, "2026-12-01", "ACTIVE");
		String token = this.issuer.issue(this.me, Set.of(role)).value();

		assertThat(this.mvc.get().uri(CYCLES).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange())
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(this.mvc.get()
			.uri(CYCLES + "/" + cycle + "/summary")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange()).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(this.mvc.get().uri(CYCLES).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private long cycle(long plotId, String plantingDate, String status) {
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date, status)
				values (?, ?, cast(? as date), cast(? as date) + 90, ?) returning id
				""", Long.class, plotId, this.beans, plantingDate, plantingDate, status);
	}

	private void expect(long cycleId, String quantity, int unitId) {
		this.jdbc.update("update crop_cycles set planned_quantity = ?::numeric, planned_unit_id = ? where id = ?",
				quantity, unitId, cycleId);
	}

	private void harvest(long cycleId, String quantity, int unitId, String lost) {
		this.jdbc.update("""
				insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, loss_quantity)
				values (?, date '2026-10-01', ?::numeric, ?, ?::numeric)
				""", cycleId, quantity, unitId, lost);
	}

	private void cost(long cycleId, String category, String amount, String date) {
		this.jdbc.update("""
				insert into expenses (crop_cycle_id, category, amount_lkr, expense_date)
				values (?, ?, cast(? as numeric), cast(? as date))
				""", cycleId, category, amount, date);
	}

	private void income(Long cycleId, String amount) {
		this.jdbc.update("""
				insert into farm_income (farmer_id, crop_cycle_id, source, amount_lkr, income_date)
				values (?, ?, 'OTHER', cast(? as numeric), date '2026-09-01')
				""", this.me, cycleId, amount);
	}

	private MvcTestResult get(String uri) {
		String token = this.issuer.issue(this.me, Set.of("FARMER")).value();
		return this.mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

}
