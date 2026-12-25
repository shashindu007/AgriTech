package lk.agritech.connect.crops;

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
import org.junit.jupiter.params.provider.CsvSource;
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
 * The work done for a farmer's crop cycles (ATC-018): real tokens, the whole security
 * filter chain and a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class FarmActivitiesApiTests {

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
	void onlyFarmersHaveActivities(String role) {
		assertThat(send(HttpMethod.GET, this.myCycle, null, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, this.myCycle, work("WEEDING", ""), role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@ParameterizedTest
	@ValueSource(strings = { "WATERING", "WEEDING", "PRUNING", "SPRAYING", "PEST_OBSERVATION", "OTHER" })
	void recordsEachKindOfWorkWithOnlyADate(String type) {
		MvcTestResult result = record(this.myCycle, work(type, ""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.activityType").isEqualTo(type);
		assertThat(result).bodyJson().extractingPath("$.activityDate").isEqualTo("2026-12-10");
		assertThat(result).bodyJson().extractingPath("$.waterAmount").isNull();
		assertThat(result).bodyJson().extractingPath("$.waterUnitId").isNull();
		assertThat(result).bodyJson().extractingPath("$.notes").isNull();
	}

	@Test
	void recordsWateringWithItsAmountAndNotes() {
		MvcTestResult result = record(this.myCycle,
				work("WATERING", water("200.5", LITRE) + ", \"notes\": \"  Test drip line  \""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.waterAmount").isEqualTo(200.5);
		assertThat(result).bodyJson().extractingPath("$.waterUnit.nameEn").isEqualTo("Litre");
		assertThat(result).bodyJson().extractingPath("$.notes").isEqualTo("Test drip line");
	}

	@Test
	void listsTheLatestWorkFirst() {
		record(this.myCycle, work("WEEDING", "").replace("2026-12-10", "2026-12-12"));
		record(this.myCycle, work("WATERING", ""));
		record(this.myCycle, work("PRUNING", "").replace("2026-12-10", "2026-12-12"));

		assertThat(list(this.myCycle)).hasStatusOk()
			.bodyJson()
			.extractingPath("$[*].activityType")
			.isEqualTo(List.of("PRUNING", "WEEDING", "WATERING"));
	}

	@Test
	void theTypeAndDateAreNeeded() {
		assertThat(fieldsOf(record(this.myCycle, "{}"))).containsExactlyInAnyOrder("activityType", "activityDate");
	}

	@Test
	void todayIsAllowedButNotTomorrow() {
		LocalDate today = LocalDate.now(ZoneId.of("Asia/Colombo"));

		assertThat(record(this.myCycle, work("WEEDING", "").replace("2026-12-10", today.toString())))
			.hasStatus(HttpStatus.CREATED);
		assertThat(
				fieldsOf(record(this.myCycle, work("WEEDING", "").replace("2026-12-10", today.plusDays(1).toString()))))
			.containsExactly("activityDate");
	}

	@ParameterizedTest
	@CsvSource({ "0, 8, waterAmount", "-1, 8, waterAmount", "1.2345, 8, waterAmount", "5, null, waterUnitId",
			"5, 5, waterUnitId", "5, 99, waterUnitId", "null, 8, waterAmount" })
	void aWaterAmountThatDoesNotFitIsRejected(String amount, String unitId, String field) {
		String more = ", \"waterAmount\": " + amount + ", \"waterUnitId\": " + unitId;

		assertThat(fieldsOf(record(this.myCycle, work("WATERING", more)))).containsExactly(field);
		assertThat(list(this.myCycle)).bodyJson().extractingPath("$").isEqualTo(List.of());
	}

	@Test
	void fertilizingNeedsItsOwnRecord() {
		assertThat(fieldsOf(record(this.myCycle, work("FERTILIZING", "")))).containsExactly("activityType");
	}

	@Test
	void onlyWateringHasAWaterAmount() {
		assertThat(fieldsOf(record(this.myCycle, work("WEEDING", water("5", LITRE))))).containsExactly("waterAmount");
	}

	@Test
	void notesThatAreTooLongAreRejected() {
		String notes = ", \"notes\": \"" + "a".repeat(2001) + "\"";

		assertThat(fieldsOf(record(this.myCycle, work("OTHER", notes)))).containsExactly("notes");
	}

	@Test
	void aFinishedCropKeepsItsWorkButTakesNoMore() {
		record(this.myCycle, work("WEEDING", ""));
		this.jdbc.update("update crop_cycles set current_stage = 'COMPLETED', status = 'COMPLETED' where id = ?",
				this.myCycle);

		assertThat(record(this.myCycle, work("WATERING", ""))).hasStatus(HttpStatus.CONFLICT);
		assertThat(list(this.myCycle)).bodyJson().extractingPath("$[*].activityType").isEqualTo(List.of("WEEDING"));
	}

	@Test
	void aCropOnARemovedPlotKeepsItsWorkButTakesNoMore() {
		record(this.myCycle, work("WEEDING", ""));
		this.jdbc.update("update plots set archived_at = now()");

		assertThat(record(this.myCycle, work("WATERING", ""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(list(this.myCycle)).bodyJson().extractingPath("$[*].activityType").isEqualTo(List.of("WEEDING"));
		assertThat(list(this.theirCycle)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void theWorkOfAnotherFarmerIsNotFound() {
		assertThat(list(this.theirCycle)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(record(this.theirCycle, work("WEEDING", ""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.jdbc.queryForObject("select count(*) from farm_activities", Integer.class)).isZero();
	}

	private long cycle(long farmerId, int cropId) {
		long plotId = this.farms.plot(this.farms.farm(farmerId, "Test Farm"), "Test Field");
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, cropId);
	}

	private static String work(String type, String more) {
		return "{\"activityType\": \"%s\", \"activityDate\": \"2026-12-10\"%s}".formatted(type, more);
	}

	private static String water(String amount, int unitId) {
		return ", \"waterAmount\": " + amount + ", \"waterUnitId\": " + unitId;
	}

	private static String uri(long cycleId) {
		return "/api/crops/crop-cycles/" + cycleId + "/activities";
	}

	private MvcTestResult list(long cycleId) {
		return send(HttpMethod.GET, cycleId, null, "FARMER");
	}

	private MvcTestResult record(long cycleId, String json) {
		return send(HttpMethod.POST, cycleId, json, "FARMER");
	}

	/** Always signed in as me, with this role. */
	private MvcTestResult send(HttpMethod method, long cycleId, String json, String role) {
		String token = this.issuer.issue(this.me, Set.of(role)).value();
		var request = this.mvc.method(method).uri(uri(cycleId)).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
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
