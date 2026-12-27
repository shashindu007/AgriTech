package lk.agritech.connect.crops;

import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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
 * The photos of a farmer's crop records (ATC-023): real tokens, the whole security filter
 * chain and a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class RecordPhotosApiTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long me;

	private long other;

	private long myCycle;

	private long theirCycle;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.jdbc.update("insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE')");
		this.me = this.farms.farmer();
		this.other = this.farms.farmer();
		this.myCycle = cycle(this.me);
		this.theirCycle = cycle(this.other);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from record_photos");
		this.jdbc.update("delete from files");
		this.jdbc.update("delete from harvests");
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
	void onlyFarmersHaveCropPhotos(String role) {
		assertThat(send(HttpMethod.GET, uri(this.myCycle), null, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, uri(this.myCycle), photo(file(this.me), ""), role))
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.DELETE, uri(this.myCycle) + "/1", null, role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void addsPhotosToTheCropItsWorkAndItsHarvests() {
		long activity = activity(this.myCycle);
		long harvest = harvest(this.myCycle);

		MvcTestResult ofCrop = add(this.myCycle, photo(file(this.me), ", \"caption\": \" Test leaves \""));
		assertThat(ofCrop).hasStatus(HttpStatus.CREATED);
		assertThat(ofCrop).bodyJson().extractingPath("$.caption").isEqualTo("Test leaves");
		assertThat(ofCrop).bodyJson().extractingPath("$.activityId").isNull();
		assertThat(ofCrop).bodyJson().extractingPath("$.harvestId").isNull();
		assertThat(add(this.myCycle, photo(file(this.me), ", \"caption\": \" \", \"activityId\": " + activity)))
			.hasStatus(HttpStatus.CREATED);
		assertThat(add(this.myCycle, photo(file(this.me), ", \"harvestId\": " + harvest)))
			.hasStatus(HttpStatus.CREATED);

		MvcTestResult list = list(this.myCycle);
		assertThat(list).hasStatusOk();
		assertThat(list).bodyJson().extractingPath("$.length()").isEqualTo(3);
		assertThat(list).bodyJson().extractingPath("$[1].caption").isNull();
		assertThat(list).bodyJson().extractingPath("$[1].activityId").isEqualTo((int) activity);
		assertThat(list).bodyJson().extractingPath("$[2].harvestId").isEqualTo((int) harvest);
	}

	@Test
	void eachRecordHasAtMostThreePhotos() {
		String ofWork = ", \"activityId\": " + activity(this.myCycle);
		for (int number = 0; number < 3; number++) {
			assertThat(add(this.myCycle, photo(file(this.me), ""))).hasStatus(HttpStatus.CREATED);
			assertThat(add(this.myCycle, photo(file(this.me), ofWork))).hasStatus(HttpStatus.CREATED);
		}

		assertThat(add(this.myCycle, photo(file(this.me), ""))).hasStatus(HttpStatus.CONFLICT);
		assertThat(add(this.myCycle, photo(file(this.me), ofWork))).hasStatus(HttpStatus.CONFLICT);
		// Other work of the same crop has its own three
		assertThat(add(this.myCycle, photo(file(this.me), ", \"activityId\": " + activity(this.myCycle))))
			.hasStatus(HttpStatus.CREATED);
		assertThat(count()).isEqualTo(7);
	}

	@Test
	void onlyMyOwnUnusedCropPhotosAreTaken() {
		long used = file(this.me);
		assertThat(add(this.myCycle, photo(used, ""))).hasStatus(HttpStatus.CREATED);

		assertThat(fieldsOf(add(this.myCycle, photo(used, "")))).containsExactly("fileId");
		assertThat(fieldsOf(add(this.myCycle, photo(file(this.other), "")))).containsExactly("fileId");
		assertThat(fieldsOf(add(this.myCycle, photo(file(this.me, "LISTING_PHOTO"), "")))).containsExactly("fileId");
		assertThat(fieldsOf(add(this.myCycle, photo(0, "")))).containsExactly("fileId");
		assertThat(fieldsOf(add(this.myCycle, "{}"))).containsExactly("fileId");
		assertThat(count()).isOne();
	}

	@Test
	void theCaptionHasALimit() {
		assertThat(fieldsOf(add(this.myCycle, photo(file(this.me), ", \"caption\": \"" + "a".repeat(201) + "\""))))
			.containsExactly("caption");
	}

	@Test
	void theWorkOrHarvestIsOfThisCrop() {
		long file = file(this.me);

		assertThat(add(this.myCycle, photo(file, ", \"activityId\": " + activity(this.theirCycle))))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(add(this.myCycle, photo(file, ", \"harvestId\": " + harvest(this.theirCycle))))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(fieldsOf(add(this.myCycle, photo(file,
				", \"activityId\": %d, \"harvestId\": %d".formatted(activity(this.myCycle), harvest(this.myCycle))))))
			.containsExactly("harvestId");
		assertThat(count()).isZero();
	}

	@Test
	void aRemovedPhotoIsGoneAndItsFileCanBeDeleted() {
		long file = file(this.me);
		long photoId = idOf(add(this.myCycle, photo(file, "")));
		String fileUri = "/api/shared/files/" + file;
		assertThat(send(HttpMethod.DELETE, fileUri, null, "FARMER")).hasStatus(HttpStatus.CONFLICT);

		assertThat(remove(this.myCycle, photoId)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(count()).isZero();
		assertThat(remove(this.myCycle, photoId)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.DELETE, fileUri, null, "FARMER")).hasStatus2xxSuccessful();
	}

	@Test
	void thePhotosOfAnotherFarmerAreNotFound() {
		long theirPhoto = this.jdbc.queryForObject(
				"insert into record_photos (crop_cycle_id, file_id) values (?, ?) returning id", Long.class,
				this.theirCycle, file(this.other));

		assertThat(list(this.theirCycle)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(add(this.theirCycle, photo(file(this.me), ""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(remove(this.theirCycle, theirPhoto)).hasStatus(HttpStatus.NOT_FOUND);
		// Also not with the address of my own crop
		assertThat(remove(this.myCycle, theirPhoto)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(count()).isOne();
	}

	@Test
	void aFinishedCropKeepsItsPhotosButTheyCannotChange() {
		long photoId = idOf(add(this.myCycle, photo(file(this.me), "")));
		this.jdbc.update("update crop_cycles set current_stage = 'COMPLETED', status = 'COMPLETED' where id = ?",
				this.myCycle);

		assertThat(add(this.myCycle, photo(file(this.me), ""))).hasStatus(HttpStatus.CONFLICT);
		assertThat(remove(this.myCycle, photoId)).hasStatus(HttpStatus.CONFLICT);
		assertThat(list(this.myCycle)).bodyJson().extractingPath("$.length()").isEqualTo(1);
	}

	@Test
	void aCropOnARemovedPlotKeepsItsPhotosButTheyCannotChange() {
		long photoId = idOf(add(this.myCycle, photo(file(this.me), "")));
		this.jdbc.update("update plots set archived_at = now()");

		assertThat(add(this.myCycle, photo(file(this.me), ""))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(remove(this.myCycle, photoId)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(list(this.myCycle)).bodyJson().extractingPath("$.length()").isEqualTo(1);
	}

	private int count() {
		return this.jdbc.queryForObject("select count(*) from record_photos", Integer.class);
	}

	private long cycle(long farmerId) {
		long plotId = this.farms.plot(this.farms.farm(farmerId, "Test Farm"), "Test Field");
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				select ?, id, date '2026-12-01', date '2027-03-01' from crops returning id
				""", Long.class, plotId);
	}

	private long activity(long cycleId) {
		return this.jdbc.queryForObject("""
				insert into farm_activities (crop_cycle_id, activity_type, activity_date)
				values (?, 'WEEDING', date '2026-12-10') returning id
				""", Long.class, cycleId);
	}

	private long harvest(long cycleId) {
		return this.jdbc.queryForObject("""
				insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_kg)
				values (?, date '2026-12-10', 100, 5, 100) returning id
				""", Long.class, cycleId);
	}

	private long file(long owner) {
		return file(owner, "CROP_PHOTO");
	}

	private long file(long owner, String purpose) {
		return this.jdbc.queryForObject("""
				insert into files (owner_id, purpose, content_type, size_bytes, storage_key, scan_status)
				values (?, ?, 'image/jpeg', 10, ?, 'CLEAN') returning id
				""", Long.class, owner, purpose, UUID.randomUUID() + ".jpg");
	}

	private static String photo(long fileId, String more) {
		return "{\"fileId\": %d%s}".formatted(fileId, more);
	}

	private static String uri(long cycleId) {
		return "/api/crops/crop-cycles/" + cycleId + "/photos";
	}

	private MvcTestResult list(long cycleId) {
		return send(HttpMethod.GET, uri(cycleId), null, "FARMER");
	}

	private MvcTestResult add(long cycleId, String json) {
		return send(HttpMethod.POST, uri(cycleId), json, "FARMER");
	}

	private MvcTestResult remove(long cycleId, long photoId) {
		return send(HttpMethod.DELETE, uri(cycleId) + "/" + photoId, null, "FARMER");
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

	private static long idOf(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return ((Number) JsonPath.read(body(result), "$.id")).longValue();
	}

	private static List<String> fieldsOf(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		return JsonPath.read(body(result), "$.errors[*].field");
	}

	private static String body(MvcTestResult result) {
		try {
			return result.getResponse().getContentAsString();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
