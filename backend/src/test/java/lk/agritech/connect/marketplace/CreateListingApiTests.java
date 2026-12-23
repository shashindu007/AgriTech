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
 * Creating produce listings (ATC-054): real tokens, the whole security filter chain and a
 * real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class CreateListingApiTests {

	private static final String LISTINGS = "/api/marketplace/listings";

	private static final int KG = 5;

	private static final int LITRE = 8;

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

	private long theirHarvest;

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
		this.theirHarvest = harvest(this.theirCycle);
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

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(LISTINGS + "/mine").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersHaveListings(String role) {
		assertThat(send(HttpMethod.GET, LISTINGS + "/mine", null, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.GET, LISTINGS + "/sources", null, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, LISTINGS, harvested(this.myHarvest, "10"), role))
			.hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void aListingFromAHarvestTakesItsDetailsFromTheRecord() {
		MvcTestResult result = create(harvested(this.myHarvest, "50.5"));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.listingKind").isEqualTo("HARVESTED");
		assertThat(result).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.variety.nameEn").isEqualTo("Test Green");
		assertThat(result).bodyJson().extractingPath("$.gradeCode").isEqualTo("A");
		assertThat(result).bodyJson().extractingPath("$.quantityTotal").isEqualTo(50.5);
		assertThat(result).bodyJson().extractingPath("$.quantityAvailable").isEqualTo(50.5);
		assertThat(result).bodyJson().extractingPath("$.unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.readyDate").isEqualTo("2026-12-10");
		assertThat(result).bodyJson().extractingPath("$.district.nameEn").isEqualTo("Kandy");
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("DRAFT");
	}

	@Test
	void aPlannedListingIsMarkedAsPlannedAndHasNoGrade() {
		MvcTestResult result = create(planned(this.myCycle, "300", PIECE, TODAY));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.listingKind").isEqualTo("PLANNED");
		assertThat(result).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.gradeCode").isNull();
		assertThat(result).bodyJson().extractingPath("$.unit.nameEn").isEqualTo("Piece");
		assertThat(result).bodyJson().extractingPath("$.readyDate").isEqualTo(TODAY.toString());
		assertThat(result).bodyJson().extractingPath("$.district.nameEn").isEqualTo("Kandy");
		assertThat(committed()).isEqualByComparingTo("0");
	}

	@Test
	void theAnswerDoesNotShowTheFarmOrPlot() throws UnsupportedEncodingException {
		assertThat(create(harvested(this.myHarvest, "10")).getResponse().getContentAsString())
			.doesNotContain("Test Farm", "Test Field", "plot");
	}

	@Test
	void theSameProduceIsNeverListedTwice() {
		// 100 harvested, 10 lost
		assertThat(create(harvested(this.myHarvest, "60"))).hasStatus(HttpStatus.CREATED);
		assertThat(create(harvested(this.myHarvest, "30.001"))).hasStatus(HttpStatus.CONFLICT)
			.bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("Only 30 Kilogram of this harvest is left. Lower the quantity.");
		assertThat(create(harvested(this.myHarvest, "30"))).hasStatus(HttpStatus.CREATED);
		assertThat(create(harvested(this.myHarvest, "1"))).hasStatus(HttpStatus.CONFLICT)
			.bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("Everything from this harvest is already in listings.");
		assertThat(committed()).isEqualByComparingTo("90");
		assertThat(count()).isEqualTo(2);
	}

	@Test
	void twoListingsAtTheSameMomentCannotBothTakeTheProduce() {
		List<Integer> answers = Stream
			.generate(() -> CompletableFuture
				.supplyAsync(() -> create(harvested(this.myHarvest, "60")).getResponse().getStatus()))
			.limit(4)
			.toList()
			.stream()
			.map(CompletableFuture::join)
			.toList();

		assertThat(answers).containsExactlyInAnyOrder(201, 409, 409, 409);
		assertThat(committed()).isEqualByComparingTo("60");
	}

	@Test
	void theSourcesAreMyHarvestsWithStockAndMyActiveCrops() {
		create(harvested(this.myHarvest, "40"));

		MvcTestResult result = send(HttpMethod.GET, LISTINGS + "/sources", null, "FARMER");
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson()
			.extractingPath("$.harvests[*].harvestId")
			.isEqualTo(List.of((int) this.myHarvest));
		assertThat(result).bodyJson().extractingPath("$.harvests[0].available").isEqualTo(50.0);
		assertThat(result).bodyJson().extractingPath("$.crops[*].cropCycleId").isEqualTo(List.of((int) this.myCycle));
		assertThat(result).bodyJson().extractingPath("$.crops[0].plotName").isEqualTo("Test Field");
	}

	@Test
	void aFinishedCropCanSellItsHarvestButIsNotPlannedAnyMore() {
		create(harvested(this.myHarvest, "40"));
		this.jdbc.update("update crop_cycles set current_stage = 'COMPLETED', status = 'COMPLETED' where id = ?",
				this.myCycle);

		assertThat(create(harvested(this.myHarvest, "50"))).hasStatus(HttpStatus.CREATED);
		assertThat(create(planned(this.myCycle, "10", KG, TODAY))).hasStatus(HttpStatus.NOT_FOUND);
		MvcTestResult sources = send(HttpMethod.GET, LISTINGS + "/sources", null, "FARMER");
		assertThat(sources).bodyJson().extractingPath("$.harvests").isEqualTo(List.of());
		assertThat(sources).bodyJson().extractingPath("$.crops").isEqualTo(List.of());
	}

	@Test
	void listsOnlyMineTheNewestFirst() {
		create(harvested(this.myHarvest, "10"));
		create(harvested(this.myHarvest, "20"));
		this.jdbc.update("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id)
				select f.farmer_id, 'PLANNED', c.id, c.crop_id, 5, 5, 5, date '2027-03-01', 4
				from crop_cycles c join plots p on p.id = c.plot_id join farms f on f.id = p.farm_id where c.id = ?
				""", this.theirCycle);

		assertThat(send(HttpMethod.GET, LISTINGS + "/mine", null, "FARMER")).hasStatusOk()
			.bodyJson()
			.extractingPath("$[*].quantityTotal")
			.isEqualTo(List.of(20.0, 10.0));
	}

	@Test
	void theProduceOfAnotherFarmerIsNotFound() {
		assertThat(create(harvested(this.theirHarvest, "10"))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(create(planned(this.theirCycle, "10", KG, TODAY))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(count()).isZero();
		assertThat(this.jdbc.queryForObject("select sum(quantity_committed) from harvests", BigDecimal.class))
			.isEqualByComparingTo("0");
	}

	@Test
	void theKindAndQuantityAreNeeded() {
		assertThat(fieldsOf(create("{}"))).containsExactlyInAnyOrder("listingKind", "quantity");
	}

	@Test
	void eachKindNeedsItsOwnFieldsOnly() {
		assertThat(fieldsOf(create("{\"listingKind\": \"HARVESTED\", \"quantity\": 1}"))).containsExactly("harvestId");
		assertThat(fieldsOf(create("{\"listingKind\": \"PLANNED\", \"quantity\": 1}")))
			.containsExactlyInAnyOrder("cropCycleId", "unitId", "readyDate");
		assertThat(fieldsOf(create(planned(this.myCycle, "1", KG, TODAY).replace("PLANNED", "HARVESTED"))))
			.containsExactlyInAnyOrder("harvestId", "cropCycleId", "unitId", "readyDate");
		assertThat(fieldsOf(create(harvested(this.myHarvest, "1").replace("HARVESTED", "PLANNED"))))
			.contains("harvestId");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-5", "1.0005", "1000000000" })
	void anInvalidQuantityIsRejected(String quantity) {
		assertThat(fieldsOf(create(harvested(this.myHarvest, quantity)))).containsOnly("quantity");
		assertThat(committed()).isEqualByComparingTo("0");
	}

	@Test
	void plannedProduceHasAProduceUnitAndIsReadyTodayOrLater() {
		assertThat(fieldsOf(create(planned(this.myCycle, "10", LITRE, TODAY)))).containsExactly("unitId");
		assertThat(fieldsOf(create(planned(this.myCycle, "10", KG, TODAY.minusDays(1))))).containsExactly("readyDate");
	}

	@Test
	void piecesAreWholeNumbers() {
		this.jdbc.update("update harvests set unit_id = ?, quantity_kg = null where id = ?", PIECE, this.myHarvest);

		assertThat(fieldsOf(create(harvested(this.myHarvest, "10.5")))).containsExactly("quantity");
		assertThat(fieldsOf(create(planned(this.myCycle, "10.5", PIECE, TODAY)))).containsExactly("quantity");
		assertThat(committed()).isEqualByComparingTo("0");
		assertThat(create(harvested(this.myHarvest, "10"))).hasStatus(HttpStatus.CREATED);
	}

	private BigDecimal committed() {
		return this.jdbc.queryForObject("select quantity_committed from harvests where id = ?", BigDecimal.class,
				this.myHarvest);
	}

	private int count() {
		return this.jdbc.queryForObject("select count(*) from produce_listings", Integer.class);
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
