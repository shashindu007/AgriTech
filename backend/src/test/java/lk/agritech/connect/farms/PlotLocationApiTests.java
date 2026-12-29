package lk.agritech.connect.farms;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.audit.AuditTestRows;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
 * Where a plot is (ATC-011). The points are public places (a lake and a city), never a
 * real farm (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
class PlotLocationApiTests {

	private static final String PLOTS = "/api/farms/plots";

	private static final String KANDY_LAKE = "{\"latitude\": 7.2917, \"longitude\": 80.6417}";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private FarmsApi farmsApi;

	private FarmsTestData data;

	private long me;

	private long myFarm;

	@BeforeEach
	void createFarm() {
		this.data = new FarmsTestData(this.jdbc);
		this.data.deleteAll();
		this.me = this.data.farmer();
		this.myFarm = this.data.farm(this.me, "Hill Farm");
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void savesThePlaceAsAMapPoint() {
		MvcTestResult result = create(KANDY_LAKE);

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.location.latitude").isEqualTo(7.2917);
		assertThat(result).bodyJson().extractingPath("$.location.longitude").isEqualTo(80.6417);
		// Longitude is x and latitude is y: about 94 km from Colombo Fort, not in the sea
		assertThat(this.jdbc.queryForObject("""
				select st_distance(location, st_setsrid(st_makepoint(79.8428, 6.9344), 4326)::geography) / 1000
				from plots
				""", Double.class)).isBetween(90.0, 100.0);
	}

	@Test
	void thePlaceIsPrivateUntilTheFarmerSharesIt() {
		long plotId = idOf(create(KANDY_LAKE));

		assertThat(this.jdbc.queryForObject("select share_exact_location from plots", Boolean.class)).isFalse();
		long someoneElse = this.data.farmer();
		assertThat(send(HttpMethod.GET, PLOTS + "/" + plotId, null, someoneElse)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.GET, PLOTS, null, someoneElse)).bodyText().isEqualTo("[]");
	}

	@Test
	void aPlotNeedsNoPlace() {
		assertThat(create("null")).hasStatus(HttpStatus.CREATED).bodyJson().extractingPath("$.location").isNull();
	}

	@Test
	void thePlaceCanBeMovedAndRemoved() {
		long plotId = idOf(create(KANDY_LAKE));
		String plot = PLOTS + "/" + plotId;

		assertThat(send(HttpMethod.PUT, plot, body("{\"latitude\": 6.9344, \"longitude\": 79.84281234}"), this.me))
			.hasStatusOk()
			.bodyJson()
			.extractingPath("$.location.longitude")
			.isEqualTo(79.842812);
		assertThat(send(HttpMethod.PUT, plot, body("null"), this.me)).hasStatusOk()
			.bodyJson()
			.extractingPath("$.location")
			.isNull();

		// The history says that the place changed, but never where it is
		assertThat(new AuditTestRows(this.jdbc).of("plots", plotId)).isNotEmpty().allSatisfy((row) -> {
			assertThat(row.after()).contains("\"locationChanged\": true");
			assertThat(row.before() + row.after()).doesNotContain("80.64", "7.29", "79.84", "6.93", "atitude");
		});
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			{"latitude": 7.29}                       | location.longitude
			{"longitude": 80.64}                     | location.latitude
			{"latitude": 80.64, "longitude": 80.64}  | location.latitude
			{"latitude": 7.29, "longitude": 7.29}    | location.longitude
			{"latitude": 5.79, "longitude": 80.64}   | location.latitude
			{"latitude": 7.29, "longitude": 82.01}   | location.longitude
			""")
	void halfAPlaceOrOneOutsideSriLankaIsA400(String location, String field) {
		MvcTestResult result = create(location);

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
		assertThat(this.jdbc.queryForObject("select count(*) from plots", Integer.class)).isZero();
	}

	@Test
	void otherModulesGetThePlacesOfPlotsInUse() {
		long withPlace = idOf(create(KANDY_LAKE));
		long without = this.data.plot(this.myFarm, "No Place");

		assertThat(this.farmsApi.findPlotLocations(List.of(withPlace, without))).containsOnlyKeys(withPlace)
			.containsValue(PlotLocation.of(new BigDecimal("7.2917"), new BigDecimal("80.6417")));
		assertThat(this.farmsApi.findPlotLocations(List.of())).isEmpty();

		send(HttpMethod.DELETE, PLOTS + "/" + withPlace, null, this.me);
		assertThat(this.farmsApi.findPlotLocations(List.of(withPlace))).isEmpty();
	}

	@Test
	void onePinServesTheSmallPlotsOfTheFarm() {
		long pinned = idOf(create(KANDY_LAKE));
		long without = this.data.plot(this.myFarm, "Three Perches");
		long otherFarm = this.data.plot(this.data.farm(this.me, "Low Farm"), "Far Away");

		Map<Long, PlotPlace> places = this.farmsApi.findPlotPlaces(List.of(pinned, without, otherFarm));

		assertThat(places.get(pinned).ownLocation()).isTrue();
		assertThat(places.get(without).ownLocation()).isFalse();
		assertThat(places.get(without).locationPlotName()).isEqualTo("North Field");
		assertThat(places.get(without).location()).isEqualTo(places.get(pinned).location()).isNotNull();
		assertThat(places.get(otherFarm).location()).isNull();
		assertThat(this.farmsApi.findPlotPlaces(List.of())).isEmpty();

		// The place of a removed plot is not used any more
		send(HttpMethod.DELETE, PLOTS + "/" + pinned, null, this.me);
		assertThat(this.farmsApi.findPlotPlaces(List.of(pinned, without))).containsOnlyKeys(without)
			.allSatisfy((id, place) -> assertThat(place.location()).isNull());
	}

	@Test
	void backgroundJobsLearnWhoseThePlotsAre() {
		long mine = this.data.plot(this.myFarm, "Mine");
		long removed = this.data.plot(this.myFarm, "Removed");
		this.jdbc.update("update plots set archived_at = now() where id = ?", removed);
		long someoneElse = this.data.farmer();
		long otherFarm = this.data.farm(someoneElse, "Low Farm");
		long theirs = this.data.plot(otherFarm, "Theirs");

		assertThat(this.farmsApi.findPlotOwners(List.of(mine, removed, theirs))).containsOnly(
				Map.entry(mine, new PlotOwner(mine, this.myFarm, "Hill Farm", this.me)),
				Map.entry(theirs, new PlotOwner(theirs, otherFarm, "Low Farm", someoneElse)));
		assertThat(this.farmsApi.findPlotOwners(List.of())).isEmpty();
	}

	@Test
	void itsOwnPinComesBeforeAnOlderOneOnTheFarm() {
		create(KANDY_LAKE);
		long own = this.data.plot(this.myFarm, "Own Pin");
		this.jdbc.update("update plots set location = st_setsrid(st_makepoint(79.8428, 6.9344), 4326) where id = ?",
				own);

		assertThat(this.farmsApi.findPlotPlaces(List.of(own)).get(own).ownLocation()).isTrue();
	}

	@Test
	void thePlaceIsNeverPrinted() {
		PlotLocation place = PlotLocation.of(new BigDecimal("7.2917"), new BigDecimal("80.6417"));

		assertThat(place.toString()).doesNotContain("7.29", "80.64");
	}

	private MvcTestResult create(String location) {
		return send(HttpMethod.POST, PLOTS, body(location).replaceFirst("\\{", "{\"farmId\": " + this.myFarm + ", "),
				this.me);
	}

	private static String body(String location) {
		return "{\"name\": \"North Field\", \"areaValue\": 1, \"areaUnitCode\": \"ACRE\", \"location\": " + location
				+ "}";
	}

	private MvcTestResult send(HttpMethod method, String path, String body, long userId) {
		var request = this.mvc.method(method)
			.uri(path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(userId, Set.of("FARMER")).value());
		return ((body != null) ? request.contentType(MediaType.APPLICATION_JSON).content(body) : request).exchange();
	}

	private static long idOf(MvcTestResult result) {
		try {
			return JsonPath.<Number>read(result.getResponse().getContentAsString(), "$.id").longValue();
		}
		catch (java.io.UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
