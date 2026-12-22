package lk.agritech.connect.marketplace;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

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
 * Publishing, editing, pausing and closing a listing (ATC-056): real tokens, the whole
 * security filter chain and a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ChangeListingApiTests {

	private static final String LISTINGS = "/api/marketplace/listings";

	private static final int KG = 5;

	private static final int PIECE = 9;

	private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Colombo"));

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long me;

	private long myCycle;

	private long myHarvest;

	private long theirCycle;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		int beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		int green = this.jdbc.queryForObject(
				"insert into crop_varieties (crop_id, name) values (?, 'Test Green') returning id", Integer.class,
				beans);
		this.me = this.farms.farmer();
		this.myCycle = cycle(this.me, beans, green);
		this.myHarvest = harvest(this.myCycle);
		this.theirCycle = cycle(this.farms.farmer(), beans, green);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from harvests");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crop_varieties");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersChangeListings(String role) {
		long id = idOf(create(harvested(this.myHarvest, "60")));

		assertThat(this.mvc.post().uri(LISTINGS + "/" + id + "/status").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(send(HttpMethod.POST, LISTINGS + "/" + id + "/status", status("ACTIVE", 0), role))
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.PUT, LISTINGS + "/" + id, edit("10", 0), role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void aListingIsPublishedPausedAndPublishedAgain() {
		long id = idOf(create(harvested(this.myHarvest, "60")));

		assertStatus(changeStatus(id, "ACTIVE", 0), "ACTIVE", 1);
		assertStatus(changeStatus(id, "PAUSED", 1), "PAUSED", 2);
		assertStatus(changeStatus(id, "ACTIVE", 2), "ACTIVE", 3);
		assertThat(committed()).isEqualByComparingTo("60");
	}

	@ParameterizedTest
	@CsvSource({ "DRAFT, PAUSED", "DRAFT, DRAFT", "ACTIVE, ACTIVE", "ACTIVE, DRAFT", "ACTIVE, SOLD_OUT",
			"PAUSED, REMOVED", "SOLD_OUT, ACTIVE", "SOLD_OUT, CLOSED", "CLOSED, ACTIVE", "CLOSED, CLOSED",
			"REMOVED, ACTIVE", "REMOVED, CLOSED" })
	void otherStatusChangesAreRefused(String from, String to) {
		long id = idOf(create(harvested(this.myHarvest, "60")));
		this.jdbc.update("update produce_listings set status = ? where id = ?", from, id);

		assertThat(changeStatus(id, to, 0)).hasStatus(HttpStatus.CONFLICT);
		assertThat(this.jdbc.queryForObject("select status from produce_listings", String.class)).isEqualTo(from);
		assertThat(committed()).isEqualByComparingTo("60");
	}

	@ParameterizedTest
	@ValueSource(strings = { "DRAFT", "ACTIVE", "PAUSED" })
	void closingGivesTheUnsoldPartBackToTheHarvest(String from) {
		long id = idOf(create(harvested(this.myHarvest, "60")));
		this.jdbc.update("update produce_listings set status = ?, quantity_available = 45 where id = ?", from, id);

		assertStatus(changeStatus(id, "CLOSED", 0), "CLOSED", 1);
		// 15 of the 60 were sold
		assertThat(committed()).isEqualByComparingTo("15");
		assertThat(create(harvested(this.myHarvest, "75"))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void aListingCanBeClosedAfterItsPlotIsRemoved() {
		long id = idOf(create(harvested(this.myHarvest, "60")));
		removePlot();

		assertThat(changeStatus(id, "CLOSED", 0)).hasStatusOk();
		assertThat(committed()).isEqualByComparingTo("0");
	}

	@Test
	void aPlannedListingIsPublishedAndClosedWithoutTouchingAHarvest() {
		long id = idOf(create(planned(this.myCycle, "300", PIECE, TODAY)));

		assertStatus(changeStatus(id, "ACTIVE", 0), "ACTIVE", 1);
		assertStatus(changeStatus(id, "CLOSED", 1), "CLOSED", 2);
		assertThat(committed()).isEqualByComparingTo("0");
	}

	@Test
	void plannedProduceIsNotPublishedAfterItsReadyDate() {
		long id = idOf(create(planned(this.myCycle, "300", KG, TODAY)));
		this.jdbc.update("update produce_listings set ready_date = ? where id = ?", TODAY.minusDays(1), id);

		assertThat(fieldsOf(changeStatus(id, "ACTIVE", 0))).containsExactly("readyDate");
		assertThat(update(id, editPlanned("300", TODAY, 0))).hasStatusOk();
		assertStatus(changeStatus(id, "ACTIVE", 1), "ACTIVE", 2);
	}

	@ParameterizedTest
	@ValueSource(strings = { "DRAFT", "PAUSED" })
	void plannedProduceIsNotPublishedAfterItsCropIsFinished(String from) {
		long id = idOf(create(planned(this.myCycle, "300", KG, TODAY)));
		this.jdbc.update("update produce_listings set status = ? where id = ?", from, id);
		this.jdbc.update("update crop_cycles set status = 'COMPLETED' where id = ?", this.myCycle);

		assertConflict(changeStatus(id, "ACTIVE", 0), "CROP_FINISHED");
		assertThat(this.jdbc.queryForObject("select status from produce_listings", String.class)).isEqualTo(from);
		// The farmer can still close it
		assertStatus(changeStatus(id, "CLOSED", 0), "CLOSED", 1);
	}

	@Test
	void aHarvestListingIsPublishedAfterItsCropIsFinished() {
		long id = idOf(create(harvested(this.myHarvest, "60")));
		this.jdbc.update("update crop_cycles set status = 'COMPLETED' where id = ?", this.myCycle);

		assertStatus(changeStatus(id, "ACTIVE", 0), "ACTIVE", 1);
	}

	@Test
	void theQuantityCanOnlyGoDownAfterThePlotIsRemoved() {
		long id = idOf(create(harvested(this.myHarvest, "60")));
		removePlot();

		assertConflict(update(id, edit("61", 0)), "PLOT_REMOVED");
		assertThat(committed()).isEqualByComparingTo("60");
		assertThat(update(id, edit("50", 0))).hasStatusOk();
		assertThat(committed()).isEqualByComparingTo("50");
	}

	@Test
	void aNewQuantityKeepsMoreOrLessOfTheHarvest() {
		long id = idOf(create(harvested(this.myHarvest, "60")));

		MvcTestResult more = update(id, edit("90", 0));
		assertThat(more).hasStatusOk();
		assertThat(more).bodyJson().extractingPath("$.quantityTotal").isEqualTo(90.0);
		assertThat(more).bodyJson().extractingPath("$.quantityAvailable").isEqualTo(90.0);
		assertThat(more).bodyJson().extractingPath("$.readyDate").isEqualTo("2026-12-10");
		assertThat(committed()).isEqualByComparingTo("90");

		assertThat(update(id, edit("20.5", 1))).hasStatusOk();
		assertThat(committed()).isEqualByComparingTo("20.5");
	}

	@Test
	void aQuantityAboveWhatIsLeftIsRefusedAndNothingChanges() {
		long id = idOf(create(harvested(this.myHarvest, "60")));
		create(harvested(this.myHarvest, "10"));

		// 90 can be sold, and the other listing has 10 of it
		assertThat(update(id, edit("80.001", 0))).hasStatus(HttpStatus.CONFLICT);
		assertThat(committed()).isEqualByComparingTo("70");
		assertThat(update(id, edit("80", 0))).hasStatusOk();
	}

	@Test
	void theQuantityStaysAboveWhatIsSold() {
		long id = idOf(create(harvested(this.myHarvest, "60")));
		this.jdbc.update("update produce_listings set quantity_available = 45 where id = ?", id);

		assertThat(fieldsOf(update(id, edit("15", 0)))).containsExactly("quantity");
		MvcTestResult result = update(id, edit("20", 0));
		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.quantityAvailable").isEqualTo(5.0);
		assertThat(committed()).isEqualByComparingTo("20");
	}

	@Test
	void theFieldsOfAnEditAreChecked() {
		long harvested = idOf(create(harvested(this.myHarvest, "60")));
		long planned = idOf(create(planned(this.myCycle, "300", PIECE, TODAY)));

		assertThat(fieldsOf(update(harvested, "{}"))).containsExactlyInAnyOrder("quantity", "version");
		assertThat(fieldsOf(update(harvested, edit("0", 0)))).containsExactly("quantity");
		assertThat(fieldsOf(update(harvested, editPlanned("10", TODAY, 0)))).containsExactly("readyDate");
		assertThat(fieldsOf(update(planned, edit("10.5", 0)))).containsExactlyInAnyOrder("quantity", "readyDate");
		assertThat(fieldsOf(update(planned, editPlanned("10", TODAY.minusDays(1), 0)))).containsExactly("readyDate");
		assertThat(fieldsOf(send(HttpMethod.POST, LISTINGS + "/" + planned + "/status", "{}", "FARMER")))
			.containsExactlyInAnyOrder("status", "version");
	}

	@ParameterizedTest
	@ValueSource(strings = { "SOLD_OUT", "CLOSED", "REMOVED" })
	void aFinishedListingCannotBeEdited(String status) {
		long id = idOf(create(harvested(this.myHarvest, "60")));
		this.jdbc.update("update produce_listings set status = ? where id = ?", status, id);

		assertThat(update(id, edit("10", 0))).hasStatus(HttpStatus.CONFLICT);
		assertThat(committed()).isEqualByComparingTo("60");
	}

	@Test
	void anOldVersionIsRefused() {
		long id = idOf(create(harvested(this.myHarvest, "60")));
		assertThat(update(id, edit("50", 0))).hasStatusOk();

		assertThat(update(id, edit("40", 0))).hasStatus(HttpStatus.CONFLICT);
		assertThat(changeStatus(id, "CLOSED", 0)).hasStatus(HttpStatus.CONFLICT);
		assertThat(committed()).isEqualByComparingTo("50");
	}

	@Test
	void closingTwiceAtTheSameMomentGivesTheProduceBackOnce() {
		create(harvested(this.myHarvest, "30"));
		long id = idOf(create(harvested(this.myHarvest, "30")));

		List<Integer> answers = Stream
			.generate(
					() -> CompletableFuture.supplyAsync(() -> changeStatus(id, "CLOSED", 0).getResponse().getStatus()))
			.limit(4)
			.toList()
			.stream()
			.map(CompletableFuture::join)
			.toList();

		assertThat(answers).containsExactlyInAnyOrder(200, 409, 409, 409);
		assertThat(committed()).isEqualByComparingTo("30");
	}

	@Test
	void theListingOfAnotherFarmerIsNotFound() {
		long id = this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id)
				select f.farmer_id, 'PLANNED', c.id, c.crop_id, 5, 5, 5, date '2099-03-01', 4
				from crop_cycles c join plots p on p.id = c.plot_id join farms f on f.id = p.farm_id where c.id = ?
				returning id
				""", Long.class, this.theirCycle);

		assertThat(changeStatus(id, "ACTIVE", 0)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(update(id, editPlanned("4", TODAY, 0))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(changeStatus(0, "ACTIVE", 0)).hasStatus(HttpStatus.NOT_FOUND);
	}

	private void removePlot() {
		this.jdbc.update(
				"update plots set archived_at = now() where id = (select plot_id from crop_cycles where id = ?)",
				this.myCycle);
	}

	/** The website chooses its message from the code. */
	private static void assertConflict(MvcTestResult result, String code) {
		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
	}

	private static void assertStatus(MvcTestResult result, String status, int version) {
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status);
		assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(version);
	}

	private long idOf(MvcTestResult created) {
		assertThat(created).hasStatus(HttpStatus.CREATED);
		return this.jdbc.queryForObject("select max(id) from produce_listings", Long.class);
	}

	private MvcTestResult changeStatus(long id, String status, int version) {
		return send(HttpMethod.POST, LISTINGS + "/" + id + "/status", status(status, version), "FARMER");
	}

	private MvcTestResult update(long id, String json) {
		return send(HttpMethod.PUT, LISTINGS + "/" + id, json, "FARMER");
	}

	private static String status(String status, int version) {
		return "{\"status\": \"%s\", \"version\": %d}".formatted(status, version);
	}

	private static String edit(String quantity, int version) {
		return "{\"quantity\": %s, \"version\": %d}".formatted(quantity, version);
	}

	private static String editPlanned(String quantity, LocalDate readyDate, int version) {
		return "{\"quantity\": %s, \"readyDate\": \"%s\", \"version\": %d}".formatted(quantity, readyDate, version);
	}

	private BigDecimal committed() {
		return this.jdbc.queryForObject("select quantity_committed from harvests where id = ?", BigDecimal.class,
				this.myHarvest);
	}

	private static String harvested(long harvestId, String quantity) {
		return "{\"listingKind\": \"HARVESTED\", \"harvestId\": %d, \"quantity\": %s}".formatted(harvestId, quantity);
	}

	private static String planned(long cycleId, String quantity, int unitId, LocalDate readyDate) {
		return """
				{"listingKind": "PLANNED", "cropCycleId": %d, "quantity": %s, "unitId": %d, "readyDate": "%s"}
				""".formatted(cycleId, quantity, unitId, readyDate);
	}

	private long cycle(long farmerId, int cropId, int varietyId) {
		long plotId = this.farms.plot(this.farms.farm(farmerId, "Test Farm"), "Test Field");
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, variety_id, planting_date, expected_harvest_date)
				values (?, ?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, cropId, varietyId);
	}

	/** 100 kg of grade A, 10 kg of it lost. */
	private long harvest(long cycleId) {
		return this.jdbc.queryForObject(
				"""
						insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_kg, grade_id, loss_quantity)
						values (?, date '2026-12-10', 100, 5, 100,
						        (select id from quality_grades where code = 'A' and crop_id is null), 10) returning id
						""",
				Long.class, cycleId);
	}

	private MvcTestResult create(String json) {
		return send(HttpMethod.POST, LISTINGS, json, "FARMER");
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
