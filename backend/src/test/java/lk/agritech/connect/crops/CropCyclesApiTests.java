package lk.agritech.connect.crops;

import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.Map;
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
 * The crop cycles on a farmer's plots (ATC-016), their stages (ATC-017) and the previous
 * crops (ATC-025): real tokens, the whole security filter chain and a real database.
 * Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class CropCyclesApiTests {

	private static final String CYCLES = "/api/crops/crop-cycles";

	private static final String HISTORY = CYCLES + "/history";

	private static final int KG = 5;

	private static final int ACRE = 1;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long me;

	private long myPlot;

	private long someoneElse;

	private long theirPlot;

	private int beans;

	private int greenBeans;

	private int carrot;

	private int redCarrot;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.me = this.farms.farmer();
		this.myPlot = this.farms.plot(this.farms.farm(this.me, "Hill Farm"), "North Field");
		this.someoneElse = this.farms.farmer();
		this.theirPlot = this.farms.plot(this.farms.farm(this.someoneElse, "Other Farm"), "Other Field");
		this.beans = crop("Test Beans");
		this.greenBeans = variety(this.beans, "Test Green");
		this.carrot = crop("Test Carrot");
		this.redCarrot = variety(this.carrot, "Test Red");
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from crop_stage_changes");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crop_varieties");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(CYCLES).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.get().uri(HISTORY).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersHaveCropCycles(String role) {
		String token = this.issuer.issue(this.me, Set.of(role)).value();

		assertThat(this.mvc.get().uri(CYCLES).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange())
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(this.mvc.get().uri(HISTORY).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange())
			.hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void plansACropWithEveryDetail() {
		MvcTestResult result = create(this.me, """
				{"plotId": %d, "cropId": %d, "varietyId": %d, "season": "MAHA", "plantingDate": "2026-12-01",
				 "expectedHarvestDate": "2027-03-01", "plannedQuantity": 500.5, "plannedUnitId": 5,
				 "notes": "  First line\\nSecond line  "}
				""".formatted(this.myPlot, this.beans, this.greenBeans));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.plotName").isEqualTo("North Field");
		assertThat(result).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.variety.nameEn").isEqualTo("Test Green");
		assertThat(result).bodyJson().extractingPath("$.season").isEqualTo("MAHA");
		assertThat(result).bodyJson().extractingPath("$.plantingDate").isEqualTo("2026-12-01");
		assertThat(result).bodyJson().extractingPath("$.expectedHarvestDate").isEqualTo("2027-03-01");
		assertThat(result).bodyJson().extractingPath("$.plannedQuantity").isEqualTo(500.5);
		assertThat(result).bodyJson().extractingPath("$.plannedUnit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.notes").isEqualTo("First line\nSecond line");
	}

	@Test
	void aNewCycleIsActiveInItsFirstStageAndTheStageHasItsDate() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, "")));

		assertThat(get(this.me, id)).bodyJson().extractingPath("$.currentStage").isEqualTo("LAND_PREP");
		assertThat(get(this.me, id)).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
		List<Map<String, Object>> stages = this.jdbc
			.queryForList("select stage, changed_by, changed_at from crop_stage_changes where crop_cycle_id = ?", id);
		assertThat(stages).singleElement()
			.satisfies((stage) -> assertThat(stage).containsEntry("stage", "LAND_PREP")
				.containsEntry("changed_by", this.me)
				.extractingByKey("changed_at")
				.isNotNull());
	}

	@Test
	void theVarietySeasonQuantityAndNotesAreOptional() {
		MvcTestResult result = create(this.me, plan(this.myPlot, this.beans, ""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.variety").isNull();
		assertThat(result).bodyJson().extractingPath("$.season").isNull();
		assertThat(result).bodyJson().extractingPath("$.plannedQuantity").isNull();
		assertThat(result).bodyJson().extractingPath("$.plannedUnitId").isNull();
	}

	@Test
	void plotCropAndDatesAreNeeded() {
		MvcTestResult result = create(this.me, "{}");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(fieldsOf(result)).containsExactlyInAnyOrder("plotId", "cropId", "plantingDate",
				"expectedHarvestDate");
	}

	@Test
	void theHarvestCannotBeBeforePlantingButCanBeTheSameDay() {
		String early = plan(this.myPlot, this.beans, "").replace("2027-03-01", "2026-11-30");
		String sameDay = plan(this.myPlot, this.beans, "").replace("2027-03-01", "2026-12-01");

		assertThat(create(this.me, early)).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(fieldsOf(create(this.me, early))).containsExactly("expectedHarvestDate");
		assertThat(create(this.me, sameDay)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void aPlannedQuantityNeedsAWeightUnit() {
		assertThat(fieldsOf(create(this.me, plan(this.myPlot, this.beans, ", \"plannedQuantity\": 5"))))
			.containsExactly("plannedUnitId");
		assertThat(fieldsOf(create(this.me, plan(this.myPlot, this.beans, quantity("5", ACRE)))))
			.containsExactly("plannedUnitId");
		assertThat(fieldsOf(create(this.me, plan(this.myPlot, this.beans, quantity("5", 99)))))
			.containsExactly("plannedUnitId");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-1", "1.2345", "1000000000" })
	void aPlannedQuantityIsAboveZeroAndFits(String quantity) {
		assertThat(fieldsOf(create(this.me, plan(this.myPlot, this.beans, quantity(quantity, KG)))))
			.containsExactly("plannedQuantity");
	}

	@Test
	void aUnitWithoutAQuantityIsNotSaved() {
		MvcTestResult result = create(this.me, plan(this.myPlot, this.beans, ", \"plannedUnitId\": 5"));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.plannedUnitId").isNull();
	}

	@Test
	void theCropAndVarietyComeFromTheListAndBelongTogether() {
		assertThat(fieldsOf(create(this.me, plan(this.myPlot, 999_999, "")))).containsExactly("cropId");
		assertThat(fieldsOf(create(this.me, plan(this.myPlot, this.beans, variety(this.redCarrot)))))
			.containsExactly("varietyId");
	}

	@Test
	void aNewCycleCannotUseADeactivatedCropOrVariety() {
		this.jdbc.update("update crop_varieties set is_active = false where id = ?", this.greenBeans);
		assertThat(fieldsOf(create(this.me, plan(this.myPlot, this.beans, variety(this.greenBeans)))))
			.containsExactly("varietyId");

		this.jdbc.update("update crops set is_active = false where id = ?", this.beans);
		assertThat(fieldsOf(create(this.me, plan(this.myPlot, this.beans, "")))).containsExactly("cropId");
	}

	@Test
	void aSeasonThatDoesNotExistIsA400() {
		assertThat(create(this.me, plan(this.myPlot, this.beans, ", \"season\": \"SPRING\"")))
			.hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void aNullCharacterInTheNotesIsA400NotAServerError() {
		MvcTestResult result = create(this.me, plan(this.myPlot, this.beans, ", \"notes\": \"a\\u0000b\""));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(fieldsOf(result)).containsExactly("notes");
	}

	@Test
	void onePlotCanHaveManyCyclesTheLatestPlantingFirst() {
		create(this.me, plan(this.myPlot, this.beans, "").replace("2026-12-01", "2026-06-01"));
		create(this.me, plan(this.myPlot, this.carrot, ""));
		long finished = idOf(create(this.me, plan(this.myPlot, this.beans, "").replace("2026-12-01", "2027-01-01")));
		this.jdbc.update("update crop_cycles set status = 'COMPLETED' where id = ?", finished);

		assertThat(list(this.me)).bodyJson()
			.extractingPath("$[*].plantingDate")
			.isEqualTo(List.of("2026-12-01", "2026-06-01", "2027-01-01"));
	}

	@Test
	void anotherFarmersPlotAndCyclesAreNotFound() {
		long theirs = idOf(create(this.someoneElse, plan(this.theirPlot, this.beans, "")));

		assertThat(create(this.me, plan(this.theirPlot, this.beans, ""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(get(this.me, theirs)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(update(this.me, theirs, change(""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(list(this.me)).bodyJson().extractingPath("$").isEqualTo(List.of());
		assertThat(get(this.someoneElse, theirs)).bodyJson().extractingPath("$.notes").isNull();
	}

	@Test
	void aCycleThatDoesNotExistIsNotFound() {
		assertThat(get(this.me, 999_999)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void aFarmerWithoutPlotsHasAnEmptyList() {
		assertThat(list(this.farms.farmer())).hasStatusOk().bodyJson().extractingPath("$").isEqualTo(List.of());
	}

	@Test
	void changesThePlanButNotThePlotOrCrop() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, "")));

		MvcTestResult result = update(this.me, id,
				change(variety(this.greenBeans) + quantity("20", KG) + ", \"season\": \"YALA\""));

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.plantingDate").isEqualTo("2026-12-05");
		assertThat(result).bodyJson().extractingPath("$.season").isEqualTo("YALA");
		assertThat(result).bodyJson().extractingPath("$.variety.nameEn").isEqualTo("Test Green");
		assertThat(result).bodyJson().extractingPath("$.plannedQuantity").isEqualTo(20.0);
		assertThat(result).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.plotName").isEqualTo("North Field");
	}

	@Test
	void anOldCycleKeepsAVarietyThatWasDeactivatedLater() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, variety(this.greenBeans))));
		this.jdbc.update("update crop_varieties set is_active = false where id = ?", this.greenBeans);

		assertThat(update(this.me, id, change(variety(this.greenBeans)))).hasStatusOk();
	}

	@ParameterizedTest
	@ValueSource(strings = { "COMPLETED", "ABANDONED" })
	void aFinishedCycleCannotChange(String status) {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, "")));
		this.jdbc.update("update crop_cycles set status = ? where id = ?", status, id);

		assertThat(update(this.me, id, change(""))).hasStatus(HttpStatus.CONFLICT);
		assertThat(get(this.me, id)).bodyJson().extractingPath("$.plantingDate").isEqualTo("2026-12-01");
	}

	@Test
	void eachStageChangeIsSavedWithItsDate() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, "")));

		MvcTestResult result = changeStage(this.me, id, "GROWING");

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.currentStage").isEqualTo("GROWING");
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
		MvcTestResult history = stageChanges(this.me, id);
		assertThat(history).bodyJson().extractingPath("$[*].stage").isEqualTo(List.of("LAND_PREP", "GROWING"));
		assertThat(history).bodyJson().extractingPath("$[1].changedAt").asString().endsWith("Z");
		assertThat(this.jdbc.queryForObject(
				"select changed_by from crop_stage_changes where crop_cycle_id = ? and stage = 'GROWING'", Long.class,
				id))
			.isEqualTo(this.me);
	}

	@Test
	void aWrongStageCanBeCorrectedToAnEarlierOne() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, "")));
		changeStage(this.me, id, "FLOWERING");

		assertThat(changeStage(this.me, id, "PLANTING")).hasStatusOk()
			.bodyJson()
			.extractingPath("$.currentStage")
			.isEqualTo("PLANTING");
	}

	@Test
	void theCompletedStageFinishesTheCycle() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, "")));

		assertThat(changeStage(this.me, id, "COMPLETED")).hasStatusOk()
			.bodyJson()
			.extractingPath("$.status")
			.isEqualTo("COMPLETED");
		assertThat(changeStage(this.me, id, "GROWING")).hasStatus(HttpStatus.CONFLICT);
		assertThat(update(this.me, id, change(""))).hasStatus(HttpStatus.CONFLICT);
		assertThat(stageChanges(this.me, id)).bodyJson()
			.extractingPath("$[*].stage")
			.isEqualTo(List.of("LAND_PREP", "COMPLETED"));
	}

	@Test
	void theSameStageTwiceIsAConflictAndSavedOnce() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, "")));
		changeStage(this.me, id, "PLANTING");

		assertThat(changeStage(this.me, id, "PLANTING")).hasStatus(HttpStatus.CONFLICT);
		assertThat(stageChanges(this.me, id)).bodyJson()
			.extractingPath("$[*].stage")
			.isEqualTo(List.of("LAND_PREP", "PLANTING"));
	}

	@Test
	void aStageIsNeededAndMustExist() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, "")));

		assertThat(fieldsOf(send(HttpMethod.POST, CYCLES + "/" + id + "/stage", "{}", this.me)))
			.containsExactly("stage");
		assertThat(changeStage(this.me, id, "SLEEPING")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void theStagesOfAnotherFarmersCropAreNotFound() {
		long theirs = idOf(create(this.someoneElse, plan(this.theirPlot, this.beans, "")));

		assertThat(changeStage(this.me, theirs, "GROWING")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(stageChanges(this.me, theirs)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(get(this.someoneElse, theirs)).bodyJson().extractingPath("$.currentStage").isEqualTo("LAND_PREP");
	}

	@Test
	void onlyFarmersChangeStages() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, "")));
		String token = this.issuer.issue(this.me, Set.of("ADMIN")).value();

		assertThat(this.mvc.post()
			.uri(CYCLES + "/" + id + "/stage")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"stage\": \"GROWING\"}")
			.exchange()).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void theHistoryHasOnlyFinishedCropsTheLatestPlantingFirst() {
		long active = idOf(create(this.me, plan(this.myPlot, this.beans, "")));
		long older = plantedOn("2025-06-01");
		long stopped = plantedOn("2026-01-10");
		long newer = plantedOn("2026-06-01");
		// Finished in another order than planted
		changeStage(this.me, newer, "COMPLETED");
		changeStage(this.me, older, "COMPLETED");
		this.jdbc.update("update crop_cycles set status = 'ABANDONED' where id = ?", stopped);

		MvcTestResult history = history(this.me);

		assertThat(history).hasStatusOk();
		assertThat(numbers(history, "$[*].id")).containsExactly(newer, stopped, older).doesNotContain(active);
		assertThat(history).bodyJson()
			.extractingPath("$[*].status")
			.isEqualTo(List.of("COMPLETED", "ABANDONED", "COMPLETED"));
		assertThat(history).bodyJson().extractingPath("$[*].plotRemoved").isEqualTo(List.of(false, false, false));
	}

	@Test
	void aPreviousCropHasItsDetailsAndTheDayItWasFinished() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans,
				variety(this.greenBeans) + quantity("20", KG) + ", \"season\": \"MAHA\", \"notes\": \"Test note\"")));
		changeStage(this.me, id, "COMPLETED");
		this.jdbc.update("""
				update crop_stage_changes set changed_at = '2026-12-20T05:00:00Z'
				where crop_cycle_id = ? and stage = 'COMPLETED'
				""", id);

		MvcTestResult history = history(this.me);

		assertThat(history).bodyJson().extractingPath("$[0].finishedAt").isEqualTo("2026-12-20T05:00:00Z");
		assertThat(history).bodyJson().extractingPath("$[0].plotName").isEqualTo("North Field");
		assertThat(history).bodyJson().extractingPath("$[0].crop.nameEn").isEqualTo("Test Beans");
		assertThat(history).bodyJson().extractingPath("$[0].variety.nameEn").isEqualTo("Test Green");
		assertThat(history).bodyJson().extractingPath("$[0].season").isEqualTo("MAHA");
		assertThat(history).bodyJson().extractingPath("$[0].plannedQuantity").isEqualTo(20.0);
		assertThat(history).bodyJson().extractingPath("$[0].plannedUnit.nameEn").isEqualTo("Kilogram");
		assertThat(history).bodyJson().extractingPath("$[0].notes").isEqualTo("Test note");
	}

	@Test
	void cropsOfARemovedPlotMoveToTheHistory() {
		long growing = idOf(create(this.me, plan(this.myPlot, this.beans, "")));
		long finished = plantedOn("2026-06-01");
		changeStage(this.me, finished, "COMPLETED");

		removePlot(this.myPlot);

		assertThat(list(this.me)).bodyJson().extractingPath("$").isEqualTo(List.of());
		MvcTestResult history = history(this.me);
		assertThat(numbers(history, "$[*].id")).containsExactly(growing, finished);
		assertThat(history).bodyJson().extractingPath("$[*].status").isEqualTo(List.of("ABANDONED", "COMPLETED"));
		assertThat(history).bodyJson().extractingPath("$[*].plotRemoved").isEqualTo(List.of(true, true));
		assertThat(history).bodyJson().extractingPath("$[0].finishedAt").isNull();
		assertThat(history).bodyJson().extractingPath("$[0].plotName").isEqualTo("North Field");
		assertThat(this.jdbc.queryForObject("select status from crop_cycles where id = ?", String.class, growing))
			.isEqualTo("ACTIVE");
	}

	@Test
	void aCropOnARemovedPlotCanBeReadButNotChanged() {
		long id = idOf(create(this.me, plan(this.myPlot, this.beans, "")));
		removePlot(this.myPlot);

		assertThat(get(this.me, id)).hasStatusOk().bodyJson().extractingPath("$.status").isEqualTo("ABANDONED");
		assertThat(stageChanges(this.me, id)).bodyJson().extractingPath("$[*].stage").isEqualTo(List.of("LAND_PREP"));
		assertThat(changeStage(this.me, id, "GROWING")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(update(this.me, id, change(""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(create(this.me, plan(this.myPlot, this.beans, ""))).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void theHistoryOfAnotherFarmerIsPrivate() {
		long theirs = idOf(create(this.someoneElse, plan(this.theirPlot, this.beans, "")));
		changeStage(this.someoneElse, theirs, "COMPLETED");
		assertThat(history(this.me)).hasStatusOk().bodyJson().extractingPath("$").isEqualTo(List.of());

		removePlot(this.theirPlot);

		assertThat(history(this.me)).bodyJson().extractingPath("$").isEqualTo(List.of());
		assertThat(get(this.me, theirs)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(stageChanges(this.me, theirs)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(numbers(history(this.someoneElse), "$[*].id")).containsExactly(theirs);
	}

	@Test
	void aFarmerWithoutPlotsHasAnEmptyHistory() {
		assertThat(history(this.farms.farmer())).hasStatusOk().bodyJson().extractingPath("$").isEqualTo(List.of());
	}

	private long plantedOn(String date) {
		return idOf(create(this.me, plan(this.myPlot, this.beans, "").replace("2026-12-01", date)));
	}

	private void removePlot(long plotId) {
		this.jdbc.update("update plots set archived_at = now() where id = ?", plotId);
	}

	private static String plan(long plotId, int cropId, String more) {
		return """
				{"plotId": %d, "cropId": %d, "plantingDate": "2026-12-01", "expectedHarvestDate": "2027-03-01"%s}
				""".formatted(plotId, cropId, more);
	}

	private static String change(String more) {
		return "{\"plantingDate\": \"2026-12-05\", \"expectedHarvestDate\": \"2027-03-05\"%s}".formatted(more);
	}

	private static String variety(int varietyId) {
		return ", \"varietyId\": " + varietyId;
	}

	private static String quantity(String quantity, int unitId) {
		return ", \"plannedQuantity\": " + quantity + ", \"plannedUnitId\": " + unitId;
	}

	private int crop(String name) {
		return this.jdbc.queryForObject("insert into crops (name_en, category) values (?, 'VEGETABLE') returning id",
				Integer.class, name);
	}

	private int variety(int cropId, String name) {
		return this.jdbc.queryForObject("insert into crop_varieties (crop_id, name) values (?, ?) returning id",
				Integer.class, cropId, name);
	}

	private MvcTestResult list(long userId) {
		return send(HttpMethod.GET, CYCLES, null, userId);
	}

	private MvcTestResult history(long userId) {
		return send(HttpMethod.GET, HISTORY, null, userId);
	}

	private MvcTestResult get(long userId, long id) {
		return send(HttpMethod.GET, CYCLES + "/" + id, null, userId);
	}

	private MvcTestResult create(long userId, String json) {
		return send(HttpMethod.POST, CYCLES, json, userId);
	}

	private MvcTestResult update(long userId, long id, String json) {
		return send(HttpMethod.PUT, CYCLES + "/" + id, json, userId);
	}

	private MvcTestResult changeStage(long userId, long id, String stage) {
		return send(HttpMethod.POST, CYCLES + "/" + id + "/stage", "{\"stage\": \"" + stage + "\"}", userId);
	}

	private MvcTestResult stageChanges(long userId, long id) {
		return send(HttpMethod.GET, CYCLES + "/" + id + "/stage-changes", null, userId);
	}

	private MvcTestResult send(HttpMethod method, String uri, String json, long userId) {
		String token = this.issuer.issue(userId, Set.of("FARMER")).value();
		var request = this.mvc.method(method).uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		if (json != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return request.exchange();
	}

	private long idOf(MvcTestResult created) {
		assertThat(created).hasStatus(HttpStatus.CREATED);
		return this.jdbc.queryForObject("select max(id) from crop_cycles", Long.class);
	}

	/** IDs in the answer; JSON has no long, so small ones are read as Integer. */
	private static List<Long> numbers(MvcTestResult result, String path) {
		try {
			List<Number> found = JsonPath.read(result.getResponse().getContentAsString(), path);
			return found.stream().map(Number::longValue).toList();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static List<String> fieldsOf(MvcTestResult result) {
		try {
			return JsonPath.read(result.getResponse().getContentAsString(), "$.errors[*].field");
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
