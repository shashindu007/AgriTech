package lk.agritech.connect.marketplace;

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
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Filters and sorting of the produce search (ATC-058), with a real database because they
 * are SQL. Listings and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ListingFilterApiTests {

	private static final String LISTINGS = "/api/marketplace/listings";

	private static final int KANDY = 4;

	private static final int GALLE = 7;

	private static final int KG = 5;

	private static final int GRAM = 6;

	private static final int TONNE = 7;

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

	private long farmer;

	private long plot;

	private int beans;

	private int tomato;

	@BeforeEach
	void createCrops() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		this.plot = this.farms.plot(this.farms.farm(this.farmer, "Test Farm"), "Test Field");
		this.beans = crop("Beans", "බෝංචි");
		this.tomato = crop("Tomato", null);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from harvests");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void filtersByCropDistrictGradeAndKind() {
		long plannedBeans = planned(this.beans, KANDY, 60, KG, TODAY.plusDays(10));
		long harvestedBeans = harvested(this.beans, GALLE, "A", TODAY.minusDays(1));
		long plannedTomato = planned(this.tomato, GALLE, 60, KG, TODAY.plusDays(10));

		assertThat(found("cropId=" + this.beans)).containsExactly(harvestedBeans, plannedBeans);
		assertThat(found("districtId=" + GALLE)).containsExactly(plannedTomato, harvestedBeans);
		assertThat(found("grade=A")).containsExactly(harvestedBeans);
		assertThat(found("grade=B")).isEmpty();
		assertThat(found("kind=HARVESTED")).containsExactly(harvestedBeans);
		assertThat(found("kind=PLANNED")).containsExactly(plannedTomato, plannedBeans);
	}

	@Test
	void everyFilterAndTheTextMustMatch() {
		long match = planned(this.beans, KANDY, 60, KG, TODAY.plusDays(10));
		planned(this.beans, GALLE, 60, KG, TODAY.plusDays(10));
		planned(this.beans, KANDY, 40, KG, TODAY.plusDays(10));
		planned(this.beans, KANDY, 60, KG, TODAY.plusDays(20));
		planned(this.tomato, KANDY, 60, KG, TODAY.plusDays(10));

		String filters = "districtId=" + KANDY + "&minKg=50&kind=PLANNED&readyBy=" + TODAY.plusDays(15);
		assertThat(found("q=beans&" + filters)).containsExactly(match);
		assertThat(found("cropId=" + this.beans + "&" + filters)).containsExactly(match);
		MvcTestResult result = send("q=beans&" + filters, "BUYER");
		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
	}

	@Test
	void theQuantityIsComparedInKilograms() {
		planned(this.beans, KANDY, 499, KG, TODAY);
		long kilograms = planned(this.beans, KANDY, 500, KG, TODAY);
		long tonne = planned(this.beans, KANDY, 1, TONNE, TODAY);
		planned(this.beans, KANDY, 9000, GRAM, TODAY);
		planned(this.beans, KANDY, 9000, PIECE, TODAY);
		planned(this.beans, KANDY, 9000, LITRE, TODAY);

		assertThat(found("minKg=500")).containsExactly(tonne, kilograms);
		assertThat(found("minKg=500.001")).containsExactly(tonne);
	}

	@Test
	void theQuantityIsWhatIsLeftNotTheTotal() {
		long listing = planned(this.beans, KANDY, 500, KG, TODAY);
		this.jdbc.update("update produce_listings set quantity_available = 100 where id = ?", listing);

		assertThat(found("minKg=100")).containsExactly(listing);
		assertThat(found("minKg=101")).isEmpty();
	}

	@Test
	void readyByIncludesTheDayItselfAndWhatIsHarvested() {
		long harvested = harvested(this.beans, KANDY, null, TODAY.minusDays(3));
		long onTheDay = planned(this.beans, KANDY, 60, KG, TODAY.plusDays(5));
		planned(this.beans, KANDY, 60, KG, TODAY.plusDays(6));

		assertThat(found("readyBy=" + TODAY.plusDays(5))).containsExactly(onTheDay, harvested);
	}

	@Test
	void sortsByNewestOrSoonest() {
		long later = planned(this.beans, KANDY, 60, KG, TODAY.plusDays(20));
		long lastWeek = harvested(this.beans, KANDY, null, TODAY.minusDays(7));
		long yesterday = harvested(this.beans, KANDY, null, TODAY.minusDays(1));
		long soon = planned(this.beans, KANDY, 60, KG, TODAY.plusDays(2));

		assertThat(found("")).containsExactly(soon, yesterday, lastWeek, later);
		assertThat(found("sort=NEWEST")).containsExactly(soon, yesterday, lastWeek, later);
		// Both harvests can be collected today, so the newest listing of the two comes
		// first
		assertThat(found("sort=SOONEST")).containsExactly(yesterday, lastWeek, soon, later);
	}

	@Test
	void plannedProduceThatIsLateComesLastInSoonest() {
		long harvested = harvested(this.beans, KANDY, null, TODAY.minusDays(7));
		long later = planned(this.beans, KANDY, 60, KG, TODAY.plusDays(20));
		long today = planned(this.beans, KANDY, 60, KG, TODAY);
		long yesterday = planned(this.beans, KANDY, 60, KG, TODAY.minusDays(1));
		long veryLate = planned(this.beans, KANDY, 60, KG, TODAY.minusDays(60));

		assertThat(found("sort=SOONEST")).containsExactly(today, harvested, later, veryLate, yesterday);
		// The normal order does not change
		assertThat(found("")).containsExactly(veryLate, yesterday, today, later, harvested);
	}

	@Test
	void exactMatchesStayFirstInEveryOrder() {
		int similarName = crop("Tomatto", null);
		long similar = planned(similarName, KANDY, 60, KG, TODAY.plusDays(1));
		long exact = planned(this.tomato, KANDY, 60, KG, TODAY.plusDays(9));

		assertThat(found("q=tomato&sort=SOONEST")).containsExactly(exact, similar);
	}

	@ParameterizedTest
	@ValueSource(strings = { "cropId=", "districtId=", "grade=", "kind=", "minKg=", "readyBy=", "sort=" })
	void anEmptyFilterIsNotUsed(String query) {
		long listing = planned(this.beans, KANDY, 60, KG, TODAY);

		assertThat(found(query)).containsExactly(listing);
	}

	@ParameterizedTest
	@ValueSource(strings = { "cropId=0", "cropId=abc", "districtId=-1", "grade=ABCDEFGHIJK", "grade=%00", "kind=OTHER",
			"minKg=0", "minKg=-5", "minKg=1.2345", "minKg=1234567890", "minKg=abc", "readyBy=2026-13-01",
			"readyBy=tomorrow", "sort=CHEAPEST" })
	void aWrongValueIs400(String query) {
		assertThat(send(query, "BUYER")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void anUnknownChoiceFindsNothing() {
		planned(this.beans, KANDY, 60, KG, TODAY);

		assertThat(found("cropId=999999")).isEmpty();
		assertThat(found("districtId=999999")).isEmpty();
		assertThat(found("grade=' or 1=1")).isEmpty();
	}

	@Test
	void theOptionsAreOnlyWhatIsForSale() {
		int carrot = crop("Carrot", null);
		harvested(this.tomato, GALLE, "B", TODAY);
		harvested(this.beans, KANDY, "A", TODAY);
		harvested(this.beans, KANDY, "A", TODAY);
		long paused = harvested(carrot, 1, "C", TODAY);
		this.jdbc.update("update produce_listings set status = 'PAUSED' where id = ?", paused);

		MvcTestResult options = options("BUYER");
		assertThat(options).hasStatusOk();
		assertThat(options).bodyJson().extractingPath("$.crops[*].nameEn").asArray().containsExactly("Beans", "Tomato");
		assertThat(options).bodyJson().extractingPath("$.crops[0].id").isEqualTo(this.beans);
		assertThat(options).bodyJson().extractingPath("$.crops[0].nameSi").isEqualTo("බෝංචි");
		assertThat(options).bodyJson()
			.extractingPath("$.districts[*].nameEn")
			.asArray()
			.containsExactly("Galle", "Kandy");
		assertThat(options).bodyJson().extractingPath("$.grades").asArray().containsExactly("A", "B");
	}

	@ParameterizedTest
	@CsvSource({ "BUYER, 200", "FARMER, 200", "ADMIN, 200", "DEALER, 403", "OFFICER, 403" })
	void onlyTheRolesOfTheSearchReadTheOptions(String role, int status) {
		assertThat(options(role)).hasStatus(status);
		assertThat(this.mvc.get().uri(LISTINGS + "/filter-options").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private List<Long> found(String query) {
		MvcTestResult result = send(query, "BUYER");
		assertThat(result).hasStatusOk();
		try {
			List<Integer> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].id");
			return ids.stream().map(Integer::longValue).toList();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private MvcTestResult options(String role) {
		return this.mvc.get()
			.uri(LISTINGS + "/filter-options")
			.header(HttpHeaders.AUTHORIZATION, bearer(role))
			.exchange();
	}

	private MvcTestResult send(String query, String role) {
		MockMvcTester.MockMvcRequestBuilder request = this.mvc.get().uri(LISTINGS);
		for (String pair : query.isEmpty() ? new String[0] : query.split("&")) {
			String[] parts = pair.split("=", 2);
			request.param(parts[0], parts[1].replace("%00", "\0"));
		}
		return request.header(HttpHeaders.AUTHORIZATION, bearer(role)).exchange();
	}

	private String bearer(String role) {
		return "Bearer " + this.issuer.issue(this.farmer, Set.of(role)).value();
	}

	private int crop(String english, String sinhala) {
		return this.jdbc.queryForObject(
				"insert into crops (name_en, name_si, category) values (?, ?, 'VEGETABLE') returning id", Integer.class,
				english, sinhala);
	}

	private long cycle(int cropId) {
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-01-01', date '2026-04-01') returning id
				""", Long.class, this.plot, cropId);
	}

	/** An active listing of produce that is not harvested yet. */
	private long planned(int cropId, int districtId, int quantity, int unitId, LocalDate readyDate) {
		return this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, ?, ?, ?, ?, ?, 'ACTIVE') returning id
				""", Long.class, this.farmer, cycle(cropId), cropId, quantity, quantity, unitId, readyDate, districtId);
	}

	/** An active listing of 60 kg from a recorded harvest. The grade may be null. */
	private long harvested(int cropId, int districtId, String grade, LocalDate harvestDate) {
		long cycleId = cycle(cropId);
		long harvestId = this.jdbc.queryForObject("""
				insert into harvests (crop_cycle_id, harvest_date, quantity, quantity_kg, unit_id, quantity_committed)
				values (?, ?, 60, 60, 5, 60) returning id
				""", Long.class, cycleId, harvestDate);
		return this.jdbc.queryForObject(
				"""
						insert into produce_listings (farmer_id, listing_kind, harvest_id, crop_cycle_id, crop_id, grade_id,
						                              quantity_total, quantity_available, unit_id, ready_date, district_id, status)
						values (?, 'HARVESTED', ?, ?, ?, (select id from quality_grades where code = ? and crop_id is null),
						        60, 60, 5, ?, ?, 'ACTIVE') returning id
						""",
				Long.class, this.farmer, harvestId, cycleId, cropId, grade, harvestDate, districtId);
	}

}
