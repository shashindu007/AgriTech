package lk.agritech.connect.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.Map;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Master lists (ATC-098) from the outside: real tokens, the whole security filter chain
 * and a real database. One test per acceptance criterion, plus permissions and input
 * checks.
 */
@IntegrationTest
@AutoConfigureMockMvc
class MasterListApiTests {

	private static final String ADMIN = "/api/admin/master-lists";

	private static final String CARROT = """
			{"nameEn": "Carrot", "nameSi": "කැරට්", "category": "VEGETABLE", "defaultUnitId": 5}
			""";

	/** Colombo, district 1 (seed data). */
	private static final short COLOMBO = 1;

	/** Kilogram, unit 5 (seed data). */
	private static final short KG = 5;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private Map<String, Object> colombo;

	private Map<String, Object> kg;

	@BeforeEach
	void rememberSeedRows() {
		deleteTestRows();
		this.colombo = this.jdbc.queryForMap("select name_en, name_si, name_ta from districts where id = ?", COLOMBO);
		this.kg = this.jdbc.queryForMap("select name_en, name_si, name_ta from units where id = ?", KG);
	}

	@AfterEach
	void restoreSeedRows() {
		deleteTestRows();
		this.jdbc.update("update districts set name_en = ?, name_si = ?, name_ta = ?, is_active = true where id = ?",
				this.colombo.get("name_en"), this.colombo.get("name_si"), this.colombo.get("name_ta"), COLOMBO);
		this.jdbc.update("update units set name_en = ?, name_si = ?, name_ta = ?, is_active = true where id = ?",
				this.kg.get("name_en"), this.kg.get("name_si"), this.kg.get("name_ta"), KG);
	}

	// --- Permissions
	// -----------------------------------------------------------------------

	@Test
	void noTokenIs401() {
		MvcTestResult result = this.mvc.get().uri(ADMIN + "/crops").exchange();

		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void onlyAdministratorsCanChangeTheLists() {
		assertThat(post(ADMIN + "/crops", CARROT, "FARMER")).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(get(ADMIN + "/crops", "BUYER")).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(post(ADMIN + "/districts/1/deactivate", null, "OFFICER")).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void everySignedInUserCanReadTheLists() {
		assertThat(get("/api/crops/crops", "FARMER")).hasStatusOk();
		assertThat(get("/api/shared/districts", "BUYER")).hasStatusOk();
		assertThat(get("/api/shared/units", "DEALER")).hasStatusOk();
	}

	// --- List items can be added, edited and deactivated
	// --------------------------------------

	@Test
	void administratorAddsACropAndFarmersSeeIt() {
		MvcTestResult created = post(ADMIN + "/crops", CARROT, "ADMIN");

		assertThat(created).hasStatus(HttpStatus.CREATED);
		assertThat(created).bodyJson().extractingPath("$.nameSi").isEqualTo("කැරට්");
		assertThat(created).bodyJson().extractingPath("$.active").isEqualTo(true);
		assertThat(get("/api/crops/crops", "FARMER")).bodyJson()
			.extractingPath("$[*].nameEn")
			.asArray()
			.contains("Carrot");
	}

	@Test
	void administratorEditsACrop() {
		int cropId = createCrop();

		MvcTestResult changed = put(ADMIN + "/crops/" + cropId, """
				{"nameEn": "Carrot", "nameSi": "කැරට්", "nameTa": "கேரட்", "category": "VEGETABLE"}
				""", "ADMIN");

		assertThat(changed).hasStatusOk();
		assertThat(changed).bodyJson().extractingPath("$.nameTa").isEqualTo("கேரட்");
		assertThat(changed).bodyJson().extractingPath("$.defaultUnitId").isNull();
	}

	@Test
	void deactivatedCropIsNotOfferedInForms() {
		int cropId = createCrop();

		assertThat(post(ADMIN + "/crops/" + cropId + "/deactivate", null, "ADMIN")).hasStatusOk();

		assertThat(get("/api/crops/crops", "FARMER")).bodyJson()
			.extractingPath("$[*].id")
			.asArray()
			.doesNotContain(cropId);
		assertThat(get(ADMIN + "/crops", "ADMIN")).bodyJson().extractingPath("$[*].id").asArray().contains(cropId);

		assertThat(post(ADMIN + "/crops/" + cropId + "/activate", null, "ADMIN")).hasStatusOk();
		assertThat(get("/api/crops/crops", "FARMER")).bodyJson().extractingPath("$[*].id").asArray().contains(cropId);
	}

	@Test
	void varietiesCanBeAddedTranslatedAndDeactivated() {
		int cropId = createCrop();

		MvcTestResult created = post(ADMIN + "/crops/" + cropId + "/varieties", """
				{"nameEn": "Nantes", "nameSi": "නැන්ටස්"}
				""", "ADMIN");
		assertThat(created).hasStatus(HttpStatus.CREATED);
		int varietyId = this.jdbc.queryForObject("select id from crop_varieties where crop_id = ?", Integer.class,
				cropId);

		assertThat(put(ADMIN + "/varieties/" + varietyId, """
				{"nameEn": "Nantes", "nameSi": "නැන්ටස්", "nameTa": "நான்டெஸ்"}
				""", "ADMIN")).bodyJson().extractingPath("$.nameTa").isEqualTo("நான்டெஸ்");

		assertThat(post(ADMIN + "/varieties/" + varietyId + "/deactivate", null, "ADMIN")).hasStatusOk();
		assertThat(get("/api/crops/crops/" + cropId + "/varieties", "FARMER")).bodyJson()
			.extractingPath("$")
			.asArray()
			.isEmpty();
		assertThat(get(ADMIN + "/crops/" + cropId + "/varieties", "ADMIN")).bodyJson()
			.extractingPath("$[0].active")
			.isEqualTo(false);
	}

	@Test
	void districtNamesCanBeEditedAndTheDistrictDeactivated() {
		MvcTestResult renamed = put(ADMIN + "/districts/" + COLOMBO, """
				{"nameEn": "Colombo", "nameSi": "කොළඹ", "nameTa": "கொழும்பு"}
				""", "ADMIN");
		assertThat(renamed).hasStatusOk();
		assertThat(renamed).bodyJson().extractingPath("$.nameTa").isEqualTo("கொழும்பு");

		assertThat(post(ADMIN + "/districts/" + COLOMBO + "/deactivate", null, "ADMIN")).hasStatusOk();

		assertThat(get("/api/shared/districts", "FARMER")).bodyJson().extractingPath("$[*].id").asArray().hasSize(24);
	}

	@Test
	void unitNamesChangeButCodeAndFactorStay() {
		MvcTestResult renamed = put(ADMIN + "/units/" + KG, """
				{"nameEn": "Kilogram (kg)", "nameSi": "කිලෝග්‍රෑම්"}
				""", "ADMIN");

		assertThat(renamed).hasStatusOk();
		assertThat(renamed).bodyJson().extractingPath("$.nameEn").isEqualTo("Kilogram (kg)");
		assertThat(renamed).bodyJson().extractingPath("$.code").isEqualTo("KG");
		assertThat(renamed).bodyJson().extractingPath("$.toBaseFactor").isEqualTo(1.0);
	}

	// --- Deactivated items stay on old records
	// -------------------------------------------------

	@Test
	void deactivatedCropStillShowsOnOldPrices() {
		int cropId = createCrop();
		addPrice(cropId);

		post(ADMIN + "/crops/" + cropId + "/deactivate", null, "ADMIN");

		assertThat(get("/api/prices/market-prices", "FARMER")).bodyJson()
			.extractingPath("$.items[0].crop.nameEn")
			.isEqualTo("Carrot");
		MvcTestResult crop = get("/api/crops/crops/" + cropId, "FARMER");
		assertThat(crop).hasStatusOk();
		assertThat(crop).bodyJson().extractingPath("$.active").isEqualTo(false);
	}

	// --- Input checks
	// ---------------------------------------------------------------------------

	@Test
	void missingSinhalaNameIs400WithTheField() {
		MvcTestResult result = post(ADMIN + "/crops", """
				{"nameEn": "Carrot", "nameSi": " ", "category": "VEGETABLE"}
				""", "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("nameSi");
	}

	@Test
	void sameCropNameTwiceIs409EvenInOtherCase() {
		createCrop();

		MvcTestResult result = post(ADMIN + "/crops", CARROT.replace("Carrot", "carrot"), "ADMIN");

		assertThat(result).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void databaseRefusesTheSameCropNameInOtherCase() {
		// Two saves at the same moment both pass the service check; the index must stop
		// the second.
		this.jdbc.update("insert into crops (name_en, name_si, category) values ('Carrot', 'කැරට්', 'VEGETABLE')");

		assertThatExceptionOfType(DuplicateKeyException.class).isThrownBy(() -> this.jdbc
			.update("insert into crops (name_en, name_si, category) values ('carrot', 'කැරට්', 'VEGETABLE')"));
	}

	@Test
	void databaseRefusesTheSameVarietyNameInOtherCase() {
		Integer cropId = this.jdbc.queryForObject(
				"insert into crops (name_en, name_si, category) values ('Rice', 'වී', 'GRAIN') returning id",
				Integer.class);
		this.jdbc.update("insert into crop_varieties (crop_id, name) values (?, 'Bg 360')", cropId);

		assertThatExceptionOfType(DuplicateKeyException.class).isThrownBy(
				() -> this.jdbc.update("insert into crop_varieties (crop_id, name) values (?, 'BG 360')", cropId));
	}

	@Test
	void deactivatedUnitCannotBeChosenForANewCrop() {
		post(ADMIN + "/units/" + KG + "/deactivate", null, "ADMIN");

		MvcTestResult result = post(ADMIN + "/crops", CARROT, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Choose a unit from the list.");
	}

	@Test
	void unknownIdsAre404() {
		assertThat(get("/api/crops/crops/999999", "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(post(ADMIN + "/crops/999999/varieties", "{\"nameEn\": \"X\"}", "ADMIN"))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(post(ADMIN + "/districts/99/deactivate", null, "ADMIN")).hasStatus(HttpStatus.NOT_FOUND);
	}

	// --- Helpers
	// --------------------------------------------------------------------------------

	private int createCrop() {
		post(ADMIN + "/crops", CARROT, "ADMIN");
		return this.jdbc.queryForObject("select id from crops where name_en = 'Carrot'", Integer.class);
	}

	/** One old reference price for the crop (test data only, not real prices). */
	private void addPrice(int cropId) {
		int marketId = this.jdbc.queryForObject(
				"insert into markets (name, district_id, market_type) values ('Test market', 5, 'ECONOMIC_CENTRE') "
						+ "returning id",
				Integer.class);
		long importId = this.jdbc.queryForObject("insert into price_imports (source_id, report_date, method, status) "
				+ "values (1, date '2026-11-09', 'MANUAL', 'SUCCEEDED') returning id", Long.class);
		this.jdbc.update("""
				insert into market_prices (crop_id, market_id, source_id, import_id, price_type, unit_id,
				                           price_min_lkr, price_max_lkr, price_avg_lkr, report_date)
				values (?, ?, 1, ?, 'WHOLESALE', 5, 100, 120, 110, date '2026-11-09')
				""", cropId, marketId, importId);
	}

	private void deleteTestRows() {
		this.jdbc.update("delete from market_prices");
		this.jdbc.update("delete from price_imports");
		this.jdbc.update("delete from markets");
		this.jdbc.update("delete from crop_varieties");
		this.jdbc.update("delete from crops");
	}

	private MvcTestResult get(String uri, String role) {
		return this.mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(role)).exchange();
	}

	private MvcTestResult post(String uri, String json, String role) {
		var request = this.mvc.post().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(role));
		if (json != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return request.exchange();
	}

	private MvcTestResult put(String uri, String json, String role) {
		return this.mvc.put()
			.uri(uri)
			.header(HttpHeaders.AUTHORIZATION, bearer(role))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json)
			.exchange();
	}

	private String bearer(String role) {
		return "Bearer " + this.issuer.issue(1, Set.of(role)).value();
	}

}
