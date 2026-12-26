package lk.agritech.connect.finance;

import java.io.UnsupportedEncodingException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** Income records of a farmer (ATC-027). Made-up farmers, crops and amounts only. */
@IntegrationTest
@AutoConfigureMockMvc
class IncomeApiTests {

	private static final String INCOME = "/api/finance/income";

	private static final String CYCLES = "/api/finance/cycles";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long me;

	private long someoneElse;

	private long myCycle;

	private long theirCycle;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		int beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		this.me = this.farms.farmer();
		this.someoneElse = this.farms.farmer();
		this.myCycle = cycle(this.me, beans);
		this.theirCycle = cycle(this.someoneElse, beans);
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
	void savesASaleOfACrop() {
		MvcTestResult result = record(income("SALE", "12500.50",
				", \"cropCycleId\": " + this.myCycle + ", \"description\": \"  Test shop \""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.source").isEqualTo("SALE");
		assertThat(result).bodyJson().extractingPath("$.incomeDate").isEqualTo("2026-12-10");
		assertThat(result).bodyJson().extractingPath("$.amountLkr").isEqualTo(12500.5);
		assertThat(result).bodyJson().extractingPath("$.cropCycleId").isEqualTo((int) this.myCycle);
		assertThat(result).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.plotName").isEqualTo("Test Field");
		assertThat(result).bodyJson().extractingPath("$.description").isEqualTo("Test shop");
		assertThat(this.jdbc.queryForObject("select farmer_id from farm_income", Long.class)).isEqualTo(this.me);
	}

	@Test
	void savesOtherIncomeWithoutACrop() {
		MvcTestResult result = record(income("OTHER", "800", ""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.cropCycleId").isNull();
		assertThat(result).bodyJson().extractingPath("$.crop").isNull();
		assertThat(result).bodyJson().extractingPath("$.description").isNull();
	}

	@Test
	void savedIncomeIsInTheSummaryOfItsCropOnly() {
		cost("300");
		cost("200");
		record(income("SALE", "1000", ", \"cropCycleId\": " + this.myCycle));
		record(income("OTHER", "50.25", ", \"cropCycleId\": " + this.myCycle));
		record(income("OTHER", "9999", ""));

		MvcTestResult summary = send(HttpMethod.GET, CYCLES + "/" + this.myCycle + "/summary", null, "FARMER");

		assertThat(summary).bodyJson().extractingPath("$.incomeTotalLkr").isEqualTo(1050.25);
		assertThat(summary).bodyJson().extractingPath("$.incomeCount").isEqualTo(2);
		// Two costs and two income rows must not multiply each other
		assertThat(summary).bodyJson().extractingPath("$.totalLkr").isEqualTo(500.0);
		assertThat(summary).bodyJson().extractingPath("$.expenseCount").isEqualTo(2);
	}

	@Test
	void aCropWithoutIncomeHasZero() {
		MvcTestResult list = send(HttpMethod.GET, CYCLES, null, "FARMER");

		assertThat(list).bodyJson().extractingPath("$[0].incomeTotalLkr").isEqualTo(0.0);
		assertThat(list).bodyJson().extractingPath("$[0].incomeCount").isEqualTo(0);
	}

	@Test
	void aFinishedCropOnARemovedPlotStillTakesIncome() {
		this.jdbc.update("update crop_cycles set current_stage = 'COMPLETED', status = 'COMPLETED'");
		this.jdbc.update("update plots set archived_at = now()");

		assertThat(record(income("SALE", "100", ", \"cropCycleId\": " + this.myCycle))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void listsOnlyMyIncomeTheLatestFirst() {
		record(income("SALE", "100", ", \"cropCycleId\": " + this.myCycle));
		record(income("OTHER", "300", "").replace("2026-12-10", "2026-12-12"));
		record(income("OTHER", "200", ""));
		this.jdbc.update("""
				insert into farm_income (farmer_id, source, amount_lkr, income_date)
				values (?, 'OTHER', 999, date '2026-12-11')
				""", this.someoneElse);

		MvcTestResult list = send(HttpMethod.GET, INCOME, null, "FARMER");

		assertThat(list).hasStatusOk()
			.bodyJson()
			.extractingPath("$[*].amountLkr")
			.isEqualTo(List.of(300.0, 200.0, 100.0));
		assertThat(list).bodyJson().extractingPath("$[2].crop.nameEn").isEqualTo("Test Beans");
	}

	@Test
	void noIncomeIsAnEmptyList() {
		assertThat(send(HttpMethod.GET, INCOME, null, "FARMER")).bodyJson().extractingPath("$").asArray().isEmpty();
	}

	@Test
	void theCropOfAnotherFarmerIsNotFound() {
		assertThat(record(income("SALE", "100", ", \"cropCycleId\": " + this.theirCycle)))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(record(income("SALE", "100", ", \"cropCycleId\": 999999"))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(count()).isZero();
	}

	@Test
	void theTypeDateAndAmountAreNeeded() {
		assertThat(fieldsOf(record("{}"))).containsExactlyInAnyOrder("source", "incomeDate", "amountLkr");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-5", "10.005", "10000000000" })
	void anInvalidAmountIsRejected(String amount) {
		assertThat(fieldsOf(record(income("OTHER", amount, "")))).containsExactly("amountLkr");
		assertThat(count()).isZero();
	}

	@Test
	void theDateIsNotInTheFutureAndTheDetailsAreShort() {
		LocalDate tomorrow = LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(1);

		assertThat(fieldsOf(record(income("OTHER", "100", "").replace("2026-12-10", tomorrow.toString()))))
			.containsExactly("incomeDate");
		assertThat(fieldsOf(record(income("OTHER", "100", ", \"description\": \"" + "a".repeat(201) + "\""))))
			.containsExactly("description");
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersHaveIncome(String role) {
		assertThat(send(HttpMethod.GET, INCOME, null, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, INCOME, income("OTHER", "100", ""), role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(INCOME).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private int count() {
		return this.jdbc.queryForObject("select count(*) from farm_income", Integer.class);
	}

	private void cost(String amount) {
		this.jdbc.update("""
				insert into expenses (crop_cycle_id, category, amount_lkr, expense_date)
				values (?, 'SEED', cast(? as numeric), date '2026-12-05')
				""", this.myCycle, amount);
	}

	private long cycle(long farmerId, int cropId) {
		long plotId = this.farms.plot(this.farms.farm(farmerId, "Test Farm"), "Test Field");
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, cropId);
	}

	private static String income(String source, String amount, String more) {
		return "{\"source\": \"%s\", \"incomeDate\": \"2026-12-10\", \"amountLkr\": %s%s}".formatted(source, amount,
				more);
	}

	private MvcTestResult record(String json) {
		return send(HttpMethod.POST, INCOME, json, "FARMER");
	}

	/** Always signed in as me, with this role. */
	private MvcTestResult send(HttpMethod method, String uri, String json, String role) {
		String token = this.issuer.issue(this.me, Set.of(role)).value();
		var request = this.mvc.method(method).uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		if (json != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return request.exchange();
	}

	private static List<String> fieldsOf(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		try {
			return JsonPath.read(result.getResponse().getContentAsString(), "$.errors[*].field");
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
