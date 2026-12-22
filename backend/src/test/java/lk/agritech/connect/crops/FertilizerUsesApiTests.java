package lk.agritech.connect.crops;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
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

/**
 * The fertilizer used for a farmer's crop cycles (ATC-019): real tokens, the whole
 * security filter chain and a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class FertilizerUsesApiTests {

	private static final int ACRE = 1;

	private static final int KG = 5;

	private static final int LITRE = 8;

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
		assertThat(this.mvc.post().uri(uri(this.myCycle)).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersRecordFertilizer(String role) {
		assertThat(send(HttpMethod.POST, uri(this.myCycle), use("25", KG, ""), role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void savesTheUseWithItsCostAsOneExpense() {
		MvcTestResult result = record(this.myCycle, use("25.5", KG, ", \"costLkr\": 1500.50"));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.activityType").isEqualTo("FERTILIZING");
		assertThat(result).bodyJson().extractingPath("$.activityDate").isEqualTo("2026-12-10");
		assertThat(result).bodyJson().extractingPath("$.fertilizer.productName").isEqualTo("Test fertilizer");
		assertThat(result).bodyJson().extractingPath("$.fertilizer.quantity").isEqualTo(25.5);
		assertThat(result).bodyJson().extractingPath("$.fertilizer.unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.fertilizer.costLkr").isEqualTo(1500.5);
		assertThat(this.jdbc.queryForMap("""
				select e.category, e.amount_lkr, e.expense_date::text as day, e.crop_cycle_id,
				       e.activity_id = u.activity_id as same_activity
				from expenses e join input_usages u on u.expense_id = e.id
				""")).containsEntry("category", "FERTILIZER")
			.containsEntry("amount_lkr", new BigDecimal("1500.50"))
			.containsEntry("day", "2026-12-10")
			.containsEntry("crop_cycle_id", this.myCycle)
			.containsEntry("same_activity", true);
	}

	@Test
	void theCostIsOptionalAndLiquidFertilizerIsInLitres() {
		MvcTestResult result = record(this.myCycle, use("2", LITRE, ""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.fertilizer.costLkr").isNull();
		assertThat(result).bodyJson().extractingPath("$.fertilizer.unit.nameEn").isEqualTo("Litre");
		assertThat(count("expenses")).isZero();
	}

	@Test
	void itIsListedWithTheOtherWork() {
		record(this.myCycle, use("25", KG, ""));
		send(HttpMethod.POST, activities(this.myCycle),
				"{\"activityType\": \"WEEDING\", \"activityDate\": \"2026-12-11\"}", "FARMER");

		MvcTestResult list = send(HttpMethod.GET, activities(this.myCycle), null, "FARMER");

		assertThat(list).bodyJson().extractingPath("$[*].activityType").isEqualTo(List.of("WEEDING", "FERTILIZING"));
		assertThat(list).bodyJson().extractingPath("$[0].fertilizer").isNull();
		assertThat(list).bodyJson().extractingPath("$[1].fertilizer.productName").isEqualTo("Test fertilizer");
	}

	@Test
	void everythingButTheCostIsNeeded() {
		assertThat(fieldsOf(record(this.myCycle, "{\"productName\": \"  \"}"))).containsExactlyInAnyOrder("productName",
				"quantity", "unitId", "applicationDate");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-1", "1.2345", "1000000000" })
	void anInvalidAmountIsRejected(String quantity) {
		assertThat(fieldsOf(record(this.myCycle, use(quantity, KG, "")))).containsExactly("quantity");
		assertThat(count("farm_activities")).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-5", "10.005", "10000000000" })
	void anInvalidCostIsRejected(String cost) {
		assertThat(fieldsOf(record(this.myCycle, use("25", KG, ", \"costLkr\": " + cost)))).containsExactly("costLkr");
	}

	@ParameterizedTest
	@ValueSource(ints = { ACRE, 9, 99 })
	void theUnitIsAWeightOrVolume(int unitId) {
		assertThat(fieldsOf(record(this.myCycle, use("25", unitId, "")))).containsExactly("unitId");
	}

	@Test
	void theTypeIsShortAndTheDateNotInTheFuture() {
		LocalDate tomorrow = LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(1);

		assertThat(fieldsOf(record(this.myCycle, use("25", KG, "").replace("2026-12-10", tomorrow.toString()))))
			.containsExactly("applicationDate");
		assertThat(fieldsOf(record(this.myCycle, use("25", KG, "").replace("Test fertilizer", "a".repeat(101)))))
			.containsExactly("productName");
	}

	@Test
	void aFinishedCropTakesNoMoreFertilizer() {
		this.jdbc.update("update crop_cycles set current_stage = 'COMPLETED', status = 'COMPLETED' where id = ?",
				this.myCycle);

		assertThat(record(this.myCycle, use("25", KG, ", \"costLkr\": 100"))).hasStatus(HttpStatus.CONFLICT);
		assertThat(count("expenses")).isZero();
	}

	@Test
	void theCropOfAnotherFarmerIsNotFound() {
		assertThat(record(this.theirCycle, use("25", KG, ", \"costLkr\": 100"))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(count("farm_activities")).isZero();
	}

	private int count(String table) {
		return this.jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

	private static String use(String quantity, int unitId, String more) {
		return """
				{"productName": " Test fertilizer ", "quantity": %s, "unitId": %d, "applicationDate": "2026-12-10"%s}
				""".formatted(quantity, unitId, more);
	}

	private static String activities(long cycleId) {
		return "/api/crops/crop-cycles/" + cycleId + "/activities";
	}

	private long cycle(long farmerId, int cropId) {
		long plotId = this.farms.plot(this.farms.farm(farmerId, "Test Farm"), "Test Field");
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, cropId);
	}

	private static String uri(long cycleId) {
		return "/api/crops/crop-cycles/" + cycleId + "/fertilizer-uses";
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
