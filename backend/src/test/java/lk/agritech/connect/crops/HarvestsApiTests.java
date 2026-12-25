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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * The actual harvests of a farmer's crop cycles (ATC-022): real tokens, the whole
 * security filter chain and a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class HarvestsApiTests {

	private static final int ACRE = 1;

	private static final int KG = 5;

	private static final int TONNE = 7;

	private static final int LITRE = 8;

	private static final int PIECE = 9;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private int beans;

	private long me;

	private long myCycle;

	private long theirCycle;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.beans = crop("Test Beans");
		this.me = this.farms.farmer();
		this.myCycle = cycle(this.me, this.beans);
		this.theirCycle = cycle(this.farms.farmer(), this.beans);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from harvests");
		// The grades for all crops come from the migration
		this.jdbc.update("delete from quality_grades where crop_id is not null");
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
	void onlyFarmersHaveHarvests(String role) {
		assertThat(send(HttpMethod.GET, uri(this.myCycle), null, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, uri(this.myCycle), harvest("100", KG, ""), role))
			.hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void recordsAHarvestWithEveryDetail() {
		MvcTestResult result = record(this.myCycle, harvest("450.5", KG, """
				, "gradeId": %d, "lossQuantity": 20, "lossReason": " Test rain ", "notes": " Test note "
				""".formatted(grade("B"))));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.harvestDate").isEqualTo("2026-12-10");
		assertThat(result).bodyJson().extractingPath("$.quantity").isEqualTo(450.5);
		assertThat(result).bodyJson().extractingPath("$.unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.gradeCode").isEqualTo("B");
		assertThat(result).bodyJson().extractingPath("$.lossQuantity").isEqualTo(20.0);
		assertThat(result).bodyJson().extractingPath("$.lossReason").isEqualTo("Test rain");
		assertThat(result).bodyJson().extractingPath("$.notes").isEqualTo("Test note");
		assertThat(this.jdbc.queryForObject("select crop_cycle_id from harvests", Long.class)).isEqualTo(this.myCycle);
	}

	@Test
	void theGradeLossAndNotesAreOptional() {
		MvcTestResult result = record(this.myCycle, harvest("100", KG, ""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.gradeId").isNull();
		assertThat(result).bodyJson().extractingPath("$.lossQuantity").isNull();
		assertThat(result).bodyJson().extractingPath("$.notes").isNull();
	}

	@Test
	void theKilogramsAreSavedForAWeightButNotForPieces() {
		record(this.myCycle, harvest("1.5", TONNE, ""));
		assertThat(this.jdbc.queryForObject("select quantity_kg from harvests", BigDecimal.class))
			.isEqualByComparingTo("1500");

		this.jdbc.update("delete from harvests");
		assertThat(record(this.myCycle, harvest("40", PIECE, ""))).hasStatus(HttpStatus.CREATED);
		assertThat(this.jdbc.queryForObject("select quantity_kg from harvests", BigDecimal.class)).isNull();
	}

	@Test
	void piecesAreWholeNumbers() {
		assertThat(fieldsOf(record(this.myCycle, harvest("40.5", PIECE, "")))).containsExactly("quantity");
		assertThat(fieldsOf(record(this.myCycle, harvest("40", PIECE, ", \"lossQuantity\": 1.5"))))
			.containsExactly("lossQuantity");
	}

	@Test
	void aHarvestDoesNotChangeTheExpectedQuantity() {
		this.jdbc.update("update crop_cycles set planned_quantity = 500, planned_unit_id = 5 where id = ?",
				this.myCycle);
		record(this.myCycle, harvest("100", KG, ""));

		assertThat(send(HttpMethod.GET, "/api/crops/crop-cycles/" + this.myCycle, null, "FARMER")).bodyJson()
			.extractingPath("$.plannedQuantity")
			.isEqualTo(500.0);
	}

	@Test
	void listsEveryPickingTheLatestFirst() {
		record(this.myCycle, harvest("100", KG, ""));
		record(this.myCycle, harvest("200", KG, "").replace("2026-12-10", "2026-12-12"));
		record(this.myCycle, harvest("300", KG, ""));

		assertThat(send(HttpMethod.GET, uri(this.myCycle), null, "FARMER")).hasStatusOk()
			.bodyJson()
			.extractingPath("$[*].quantity")
			.isEqualTo(List.of(200.0, 300.0, 100.0));
	}

	@Test
	void theDateQuantityAndUnitAreNeeded() {
		assertThat(fieldsOf(record(this.myCycle, "{}"))).containsExactlyInAnyOrder("harvestDate", "quantity", "unitId");
	}

	@Test
	void theDateIsFromPlantingUntilToday() {
		String tomorrow = LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(1).toString();
		for (String date : List.of("2026-11-30", tomorrow)) {
			assertThat(fieldsOf(record(this.myCycle, harvest("100", KG, "").replace("2026-12-10", date))))
				.containsExactly("harvestDate");
		}
		assertThat(record(this.myCycle, harvest("100", KG, "").replace("2026-12-10", "2026-12-01")))
			.hasStatus(HttpStatus.CREATED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "2026-12-09", "2026-12-10" })
	void thePlantingDateCanMoveUpToTheFirstHarvest(String plantingDate) {
		recordTwoPickings();

		assertThat(changePlantingDate(plantingDate)).hasStatusOk()
			.bodyJson()
			.extractingPath("$.plantingDate")
			.isEqualTo(plantingDate);
	}

	@Test
	void thePlantingDateCannotMovePastTheFirstHarvest() {
		recordTwoPickings();

		MvcTestResult result = changePlantingDate("2026-12-11");

		assertThat(fieldsOf(result)).containsExactly("plantingDate");
		assertThat(result).bodyJson()
			.extractingPath("$.errors[0].message")
			.isEqualTo("The planting date cannot be after the first harvest (2026-12-10). "
					+ "Choose that date or an earlier one.");
		assertThat(this.jdbc.queryForObject("select planting_date from crop_cycles where id = ?", LocalDate.class,
				this.myCycle))
			.isEqualTo("2026-12-01");
	}

	@Test
	void withoutItsOwnHarvestsThePlantingDateCanMoveFreely() {
		this.jdbc.update("""
				insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_kg)
				values (?, date '2026-12-10', 100, 5, 100)
				""", this.theirCycle);

		assertThat(changePlantingDate("2026-12-11")).hasStatusOk();
	}

	@ParameterizedTest
	@CsvSource({ "0, 5", "-5, 5", "10.0005, 5", "1000000000, 5", "0.1, 6", "999999999, 7" })
	void anAmountThatDoesNotFitIsRejected(String quantity, int unitId) {
		assertThat(fieldsOf(record(this.myCycle, harvest(quantity, unitId, "")))).containsExactly("quantity");
		assertThat(count()).isZero();
	}

	@ParameterizedTest
	@ValueSource(ints = { ACRE, LITRE, 999 })
	void theUnitIsAWeightOrPieces(int unitId) {
		assertThat(fieldsOf(record(this.myCycle, harvest("100", unitId, "")))).containsExactly("unitId");
	}

	@Test
	void theLossIsAboveZeroAndNotMoreThanTheHarvest() {
		assertThat(fieldsOf(record(this.myCycle, harvest("100", KG, ", \"lossQuantity\": 100.5"))))
			.containsExactly("lossQuantity");
		assertThat(fieldsOf(record(this.myCycle, harvest("100", KG, ", \"lossQuantity\": 0"))))
			.containsExactly("lossQuantity");
		assertThat(record(this.myCycle, harvest("100", KG, ", \"lossQuantity\": 100"))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void theReasonAndNotesHaveALimit() {
		String more = ", \"lossReason\": \"%s\", \"notes\": \"%s\"".formatted("a".repeat(201), "a".repeat(2001));

		assertThat(fieldsOf(record(this.myCycle, harvest("100", KG, more)))).containsExactlyInAnyOrder("lossReason",
				"notes");
	}

	@Test
	void theGradesAreForThisCropOrAllCrops() {
		int otherCrop = crop("Test Carrot");
		int mine = this.jdbc.queryForObject(
				"insert into quality_grades (crop_id, code) values (?, 'TEST1') returning id", Integer.class,
				this.beans);
		int other = this.jdbc.queryForObject(
				"insert into quality_grades (crop_id, code) values (?, 'TEST2') returning id", Integer.class,
				otherCrop);

		assertThat(send(HttpMethod.GET, "/api/crops/crops/" + this.beans + "/quality-grades", null, "FARMER"))
			.hasStatusOk()
			.bodyJson()
			.extractingPath("$[*].code")
			.isEqualTo(List.of("A", "B", "C", "TEST1"));
		assertThat(record(this.myCycle, harvest("100", KG, ", \"gradeId\": " + mine))).hasStatus(HttpStatus.CREATED);
		assertThat(fieldsOf(record(this.myCycle, harvest("100", KG, ", \"gradeId\": " + other))))
			.containsExactly("gradeId");
	}

	@Test
	void theGradesOfAnUnknownCropAreNotFound() {
		assertThat(send(HttpMethod.GET, "/api/crops/crops/0/quality-grades", null, "FARMER"))
			.hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void theDatabaseNeverLetsListingsTakeMoreThanIsLeft() {
		record(this.myCycle, harvest("100", KG, ", \"lossQuantity\": 10"));

		assertThat(this.jdbc.update("update harvests set quantity_committed = 90")).isOne();
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.jdbc.update("update harvests set quantity_committed = 90.001"));
	}

	@Test
	void aFinishedCropKeepsItsHarvestsButTakesNoMore() {
		record(this.myCycle, harvest("100", KG, ""));
		this.jdbc.update("update crop_cycles set current_stage = 'COMPLETED', status = 'COMPLETED' where id = ?",
				this.myCycle);

		assertThat(record(this.myCycle, harvest("200", KG, ""))).hasStatus(HttpStatus.CONFLICT);
		assertThat(send(HttpMethod.GET, uri(this.myCycle), null, "FARMER")).bodyJson()
			.extractingPath("$[*].quantity")
			.isEqualTo(List.of(100.0));
	}

	@Test
	void aCropOnARemovedPlotKeepsItsHarvestsButTakesNoMore() {
		record(this.myCycle, harvest("100", KG, ""));
		this.jdbc.update("update plots set archived_at = now()");

		assertThat(record(this.myCycle, harvest("200", KG, ""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.GET, uri(this.myCycle), null, "FARMER")).bodyJson()
			.extractingPath("$[*].quantity")
			.isEqualTo(List.of(100.0));
		assertThat(send(HttpMethod.GET, uri(this.theirCycle), null, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void theHarvestsOfAnotherFarmerAreNotFound() {
		assertThat(send(HttpMethod.GET, uri(this.theirCycle), null, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(record(this.theirCycle, harvest("100", KG, ""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(count()).isZero();
	}

	/** The later one is saved first, so the order of saving does not matter. */
	private void recordTwoPickings() {
		assertThat(record(this.myCycle, harvest("200", KG, "").replace("2026-12-10", "2026-12-12")))
			.hasStatus(HttpStatus.CREATED);
		assertThat(record(this.myCycle, harvest("100", KG, ""))).hasStatus(HttpStatus.CREATED);
	}

	private MvcTestResult changePlantingDate(String date) {
		return send(HttpMethod.PUT, "/api/crops/crop-cycles/" + this.myCycle,
				"{\"plantingDate\": \"%s\", \"expectedHarvestDate\": \"2027-03-01\"}".formatted(date), "FARMER");
	}

	private int count() {
		return this.jdbc.queryForObject("select count(*) from harvests", Integer.class);
	}

	private int grade(String code) {
		return this.jdbc.queryForObject("select id from quality_grades where code = ? and crop_id is null",
				Integer.class, code);
	}

	private int crop(String name) {
		return this.jdbc.queryForObject("insert into crops (name_en, category) values (?, 'VEGETABLE') returning id",
				Integer.class, name);
	}

	private static String harvest(String quantity, int unitId, String more) {
		return "{\"harvestDate\": \"2026-12-10\", \"quantity\": %s, \"unitId\": %d%s}".formatted(quantity, unitId,
				more);
	}

	private long cycle(long farmerId, int cropId) {
		long plotId = this.farms.plot(this.farms.farm(farmerId, "Test Farm"), "Test Field");
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, cropId);
	}

	private static String uri(long cycleId) {
		return "/api/crops/crop-cycles/" + cycleId + "/harvests";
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
