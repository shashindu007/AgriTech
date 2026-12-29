package lk.agritech.connect.weather;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import lk.agritech.connect.weather.internal.domain.DistrictTown;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Whether the forecasts are refreshed, for administrators (ATC-094): real tokens and a
 * real database. Weather, crops and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class WeatherStatusApiTests {

	private static final String PATH = "/api/admin/weather/status";

	/** Districts are listed by ID, from 1. The test farm is in Kandy. */
	private static final String KANDY = "$[3]";

	private static final String GALLE = "$[6]";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		long plot = this.farms.plot(this.farms.farm(this.farms.farmer(), "Secret Farm"), "Secret Field");
		this.jdbc.update("insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE')");
		this.jdbc.update("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				select ?, id, date '2026-12-01', date '2027-03-01' from crops
				""", plot);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from weather_forecasts");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void onlyAdministratorsMayLook() {
		assertThat(this.mvc.get().uri(PATH).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		for (String role : new String[] { "FARMER", "BUYER", "DEALER", "OFFICER" }) {
			assertThat(status(role)).hasStatus(HttpStatus.FORBIDDEN);
		}
	}

	@Test
	void aDistrictWithCropsNeedsAForecastAndTheOthersDoNot() {
		MvcTestResult result = status("ADMIN");

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.length()").isEqualTo(25);
		assertThat(result).bodyJson().extractingPath(KANDY + ".districtId").isEqualTo(4);
		assertThat(result).bodyJson().extractingPath(KANDY + ".state").isEqualTo("NO_DATA");
		assertThat(result).bodyJson().extractingPath(KANDY + ".fetchedAt").isNull();
		assertThat(result).bodyJson().extractingPath(GALLE + ".state").isEqualTo("NOT_IN_USE");
		assertThat(result).bodyText().doesNotContain("Secret", "farmer", "crop");
	}

	@Test
	void theNewestFetchDecidesWhetherAForecastIsLate() {
		save(DistrictTown.KANDY, "2026-12-20", Duration.ofHours(90));
		save(DistrictTown.KANDY, "2026-12-24", Duration.ofHours(7));
		save(DistrictTown.GALLE, "2026-12-20", Duration.ofHours(90));
		MvcTestResult late = status("ADMIN");
		assertThat(late).bodyJson().extractingPath(KANDY + ".state").isEqualTo("LATE");
		assertThat(late).bodyJson().extractingPath(KANDY + ".fetchedAt").isNotNull();
		assertThat(late).bodyJson().extractingPath(GALLE + ".state").isEqualTo("NOT_IN_USE");

		save(DistrictTown.KANDY, "2026-12-25", Duration.ofHours(1));
		assertThat(status("ADMIN")).bodyJson().extractingPath(KANDY + ".state").isEqualTo("OK");
	}

	@Test
	void theWorstPlaceOfADistrictCounts() {
		save(DistrictTown.KANDY, "2026-12-25", Duration.ofHours(1));
		this.jdbc.update("""
				with own as (insert into plots (farm_id, name, area_value, area_unit_id, area_sq_m, location)
				    select farm_id, 'Secret Bed', area_value, area_unit_id, area_sq_m,
				           st_setsrid(st_makepoint(80.9, 7.4), 4326) from plots returning id)
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				select own.id, crops.id, date '2026-12-01', date '2027-03-01' from own, crops
				""");
		// The first plot now uses the pin of the second one, so the farm has one place
		assertThat(status("ADMIN")).bodyJson().extractingPath(KANDY + ".placesInUse").isEqualTo(1);
		assertThat(status("ADMIN")).bodyJson().extractingPath(KANDY + ".state").isEqualTo("NO_DATA");

		this.jdbc.update("""
				update plots set location = st_setsrid(st_makepoint(80.6336, 7.2906), 4326)
				where name = 'Secret Field'
				""");
		MvcTestResult result = status("ADMIN");
		assertThat(result).bodyJson().extractingPath(KANDY + ".placesInUse").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath(KANDY + ".state").isEqualTo("NO_DATA");
		assertThat(result).bodyText().doesNotContain("Secret", "80.");
	}

	private void save(DistrictTown town, String date, Duration age) {
		this.jdbc.update("""
				insert into weather_forecasts (grid_key, latitude, longitude, source, forecast_date, fetched_at)
				values (?, ?, ?, 'OPEN_METEO', ?::date, ?)
				""", town.point().gridKey(), town.point().latitude(), town.point().longitude(), date,
				Timestamp.from(Instant.now().minus(age)));
	}

	private MvcTestResult status(String role) {
		String token = this.issuer.issue(1L, Set.of(role)).value();
		return this.mvc.get().uri(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

}
