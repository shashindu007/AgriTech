package lk.agritech.connect.crops;

import java.io.UnsupportedEncodingException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.crops.internal.domain.ExpenseCategory;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

/**
 * The costs of a farmer's crop cycles (ATC-020): real tokens, the whole security filter
 * chain and a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ExpensesApiTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long me;

	private long myCycle;

	private long theirCycle;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		int beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		this.me = this.farms.farmer();
		this.myCycle = cycle(this.me, beans);
		this.theirCycle = cycle(this.farms.farmer(), beans);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from input_usages");
		this.jdbc.update("delete from expenses");
		this.jdbc.update("delete from farm_activities");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(uri(this.myCycle)).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersHaveExpenses(String role) {
		assertThat(send(HttpMethod.GET, uri(this.myCycle), null, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, uri(this.myCycle), cost("SEED", "100", ""), role))
			.hasStatus(HttpStatus.FORBIDDEN);
	}

	@ParameterizedTest
	@EnumSource(ExpenseCategory.class)
	void recordsEachKindOfCost(ExpenseCategory category) {
		MvcTestResult result = record(this.myCycle, cost(category.name(), "1500.50", ""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.category").isEqualTo(category.name());
		assertThat(result).bodyJson().extractingPath("$.amountLkr").isEqualTo(1500.5);
		assertThat(result).bodyJson().extractingPath("$.expenseDate").isEqualTo("2026-12-10");
		assertThat(result).bodyJson().extractingPath("$.description").isNull();
		assertThat(result).bodyJson().extractingPath("$.productName").isNull();
	}

	@Test
	void savesTheDetailsWithTheRightCrop() {
		MvcTestResult result = record(this.myCycle, cost("LABOUR", "100", ", \"description\": \"  Test details  \""));

		assertThat(result).bodyJson().extractingPath("$.description").isEqualTo("Test details");
		assertThat(this.jdbc.queryForObject("select crop_cycle_id from expenses", Long.class)).isEqualTo(this.myCycle);
	}

	@Test
	void listsTheLatestFirstWithTheFertilizerCostOnce() {
		record(this.myCycle, cost("SEED", "100", ""));
		send(HttpMethod.POST, "/api/crops/crop-cycles/" + this.myCycle + "/fertilizer-uses", """
				{"productName": "Test fertilizer", "quantity": 25, "unitId": 5, "applicationDate": "2026-12-12",
				 "costLkr": 300}
				""", "FARMER");
		record(this.myCycle, cost("LABOUR", "200", ""));

		MvcTestResult list = send(HttpMethod.GET, uri(this.myCycle), null, "FARMER");

		assertThat(list).hasStatusOk()
			.bodyJson()
			.extractingPath("$[*].category")
			.isEqualTo(List.of("FERTILIZER", "LABOUR", "SEED"));
		assertThat(list).bodyJson().extractingPath("$[0].productName").isEqualTo("Test fertilizer");
		assertThat(list).bodyJson().extractingPath("$[0].amountLkr").isEqualTo(300.0);
	}

	@Test
	void theTypeDateAndAmountAreNeeded() {
		assertThat(fieldsOf(record(this.myCycle, "{}"))).containsExactlyInAnyOrder("category", "expenseDate",
				"amountLkr");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-5", "10.005", "10000000000" })
	void anInvalidAmountIsRejected(String amount) {
		assertThat(fieldsOf(record(this.myCycle, cost("SEED", amount, "")))).containsExactly("amountLkr");
		assertThat(count()).isZero();
	}

	@Test
	void theDateIsNotInTheFutureAndTheDetailsAreShort() {
		LocalDate tomorrow = LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(1);

		assertThat(fieldsOf(record(this.myCycle, cost("SEED", "100", "").replace("2026-12-10", tomorrow.toString()))))
			.containsExactly("expenseDate");
		assertThat(
				fieldsOf(record(this.myCycle, cost("SEED", "100", ", \"description\": \"" + "a".repeat(201) + "\""))))
			.containsExactly("description");
	}

	@Test
	void aFinishedCropKeepsItsCostsButTakesNoMore() {
		record(this.myCycle, cost("SEED", "100", ""));
		this.jdbc.update("update crop_cycles set current_stage = 'COMPLETED', status = 'COMPLETED' where id = ?",
				this.myCycle);

		assertThat(record(this.myCycle, cost("LABOUR", "100", ""))).hasStatus(HttpStatus.CONFLICT);
		assertThat(send(HttpMethod.GET, uri(this.myCycle), null, "FARMER")).bodyJson()
			.extractingPath("$[*].category")
			.isEqualTo(List.of("SEED"));
	}

	@Test
	void aCropOnARemovedPlotKeepsItsCostsButTakesNoMore() {
		record(this.myCycle, cost("SEED", "100", ""));
		this.jdbc.update("update plots set archived_at = now()");

		assertThat(record(this.myCycle, cost("LABOUR", "100", ""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.GET, uri(this.myCycle), null, "FARMER")).bodyJson()
			.extractingPath("$[*].category")
			.isEqualTo(List.of("SEED"));
		assertThat(send(HttpMethod.GET, uri(this.theirCycle), null, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void theCostsOfAnotherFarmerAreNotFound() {
		assertThat(send(HttpMethod.GET, uri(this.theirCycle), null, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(record(this.theirCycle, cost("SEED", "100", ""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(count()).isZero();
	}

	private int count() {
		return this.jdbc.queryForObject("select count(*) from expenses", Integer.class);
	}

	private static String cost(String category, String amount, String more) {
		return "{\"category\": \"%s\", \"expenseDate\": \"2026-12-10\", \"amountLkr\": %s%s}".formatted(category,
				amount, more);
	}

	private long cycle(long farmerId, int cropId) {
		long plotId = this.farms.plot(this.farms.farm(farmerId, "Test Farm"), "Test Field");
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, cropId);
	}

	private static String uri(long cycleId) {
		return "/api/crops/crop-cycles/" + cycleId + "/expenses";
	}

	private MvcTestResult record(long cycleId, String json) {
		return send(HttpMethod.POST, uri(cycleId), json, "FARMER");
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
