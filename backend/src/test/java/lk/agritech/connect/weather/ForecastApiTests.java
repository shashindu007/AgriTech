package lk.agritech.connect.weather;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import lk.agritech.connect.weather.internal.client.OpenMeteoClient;
import lk.agritech.connect.weather.internal.client.WeatherSourceException;
import lk.agritech.connect.weather.internal.domain.DistrictTown;
import lk.agritech.connect.weather.internal.domain.ForecastDay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The forecast API (ATC-032) from the outside: real tokens, database and Valkey. Only
 * Open-Meteo is replaced. Made-up weather only.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ForecastApiTests {

	private static final String PATH = "/api/weather/forecast";

	private static final String KANDY = PATH + "?districtId=4";

	/** A public place, not a real farm. */
	private static final String MAP_POINT = "{\"latitude\": 7.2917, \"longitude\": 80.6417}";

	private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Colombo"));

	@MockitoBean
	private OpenMeteoClient source;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private StringRedisTemplate redis;

	@BeforeEach
	void startEmpty() {
		this.jdbc.update("delete from weather_forecasts");
		forgetCache();
		given(this.source.fetchDays(any())).willReturn(days("25.3"));
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(KANDY).exchange()).hasStatus(HttpStatus.UNAUTHORIZED)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void roleWithoutAccessIs403() {
		assertThat(get(KANDY, "BUYER")).hasStatus(HttpStatus.FORBIDDEN);
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "ADMIN" })
	void farmersAndAdminsCanSeeTheForecast(String role) {
		assertThat(get(KANDY, role)).hasStatusOk();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "?districtId=0" })
	void districtIsNeeded(String query) {
		MvcTestResult result = get(PATH + query, "FARMER");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("districtId");
	}

	@Test
	void unknownDistrictIs404() {
		assertThat(get(PATH + "?districtId=99", "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void showsEachDayAndLeavesMissingValuesEmpty() {
		MvcTestResult result = get(KANDY, "FARMER");

		assertThat(result).bodyJson().extractingPath("$.districtId").isEqualTo(4);
		assertThat(result).bodyJson().extractingPath("$.source").isEqualTo("OPEN_METEO");
		assertThat(result).bodyJson().extractingPath("$.stale").isEqualTo(false);
		assertThat(result).bodyJson()
			.extractingPath("$.days[*].date")
			.asArray()
			.containsExactly(TODAY.toString(), TODAY.plusDays(1).toString());
		assertThat(result).bodyJson().extractingPath("$.days[0].tempMaxC").isEqualTo(25.3);
		assertThat(result).bodyJson().extractingPath("$.days[0].humidityPct").isEqualTo(89);
		assertThat(result).bodyJson().extractingPath("$.days[0].rainMm").isNull();
	}

	@Test
	void theSecondRequestAsksNobodyOutside() {
		get(KANDY, "FARMER");
		get(KANDY, "FARMER");
		// Also without Valkey's copy: the database has a fresh one
		forgetCache();
		MvcTestResult result = get(KANDY, "FARMER");

		assertThat(result).bodyJson().extractingPath("$.days[0].tempMaxC").isEqualTo(25.3);
		assertThat(result).bodyJson().extractingPath("$.days[0].rainMm").isNull();
		verify(this.source, times(1)).fetchDays(any());
	}

	@Test
	void aRefreshUpdatesTheSavedDays() {
		get(KANDY, "FARMER");
		makeOld();
		given(this.source.fetchDays(any())).willReturn(days("30.1"));

		MvcTestResult result = get(KANDY, "FARMER");

		assertThat(result).bodyJson().extractingPath("$.days[0].tempMaxC").isEqualTo(30.1);
		assertThat(this.jdbc.queryForObject("select count(*) from weather_forecasts", Integer.class)).isEqualTo(2);
	}

	@Test
	void whenTheSourceFailsTheOldForecastIsMarkedAndTheSourceGetsAPause() {
		get(KANDY, "FARMER");
		makeOld();
		given(this.source.fetchDays(any())).willThrow(new WeatherSourceException("down"));

		MvcTestResult first = get(KANDY, "FARMER");
		get(KANDY, "FARMER");

		assertThat(first).hasStatusOk().bodyJson().extractingPath("$.stale").isEqualTo(true);
		// One good call, one failed call, and none during the pause
		verify(this.source, times(2)).fetchDays(any());
	}

	@Test
	void whenTheSourceFailsAndNothingIsSavedItIs503() {
		given(this.source.fetchDays(any())).willThrow(new WeatherSourceException("down"));

		MvcTestResult result = get(KANDY, "FARMER");

		assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("SERVICE_UNAVAILABLE");
	}

	@Test
	void aPlotOfSomeoneElseIs404AndAdminsHaveNoPlots() {
		assertThat(get(PATH + "/plots/999999", "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(get(PATH + "/plots/1", "ADMIN")).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void aMapPointGetsAForecastWithoutItsCoordinates() {
		MvcTestResult result = post(MAP_POINT);

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.place.kind").isEqualTo("MAP_POINT");
		assertThat(result).bodyJson().extractingPath("$.districtId").isNull();
		assertThat(result).bodyText().doesNotContain("7.29", "80.64");
		assertThat(this.jdbc.queryForObject("select max(latitude) from weather_forecasts", BigDecimal.class))
			.isEqualByComparingTo("7.292");
	}

	@Test
	void aMapPointMustBeInSriLanka() {
		MvcTestResult result = post("{\"latitude\": 80.64, \"longitude\": 80.64}");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("latitude");
	}

	@Test
	void after30MapPointsInAnHourItIs429() {
		for (int i = 0; i < 30; i++) {
			assertThat(post(MAP_POINT)).hasStatusOk();
		}

		assertThat(post(MAP_POINT)).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
		// A district is not counted
		assertThat(get(KANDY, "FARMER")).hasStatusOk();
	}

	@Test
	void townsHaveTheIdsOfTheDistrictsTable() {
		List<Map<String, Object>> districts = this.jdbc.queryForList("select id, name_en from districts order by id");

		assertThat(districts).hasSize(DistrictTown.values().length).allSatisfy((row) -> {
			DistrictTown town = DistrictTown.ofDistrict(((Number) row.get("id")).intValue()).orElseThrow();
			assertThat(town.name().replace('_', ' ')).isEqualToIgnoringCase((String) row.get("name_en"));
		});
	}

	private MvcTestResult get(String uri, String role) {
		String token = this.issuer.issue(1L, Set.of(role)).value();
		return this.mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

	private MvcTestResult post(String point) {
		String token = this.issuer.issue(1L, Set.of("FARMER")).value();
		return this.mvc.post()
			.uri(PATH + "/map-point")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(point)
			.exchange();
	}

	private void makeOld() {
		this.jdbc.update("update weather_forecasts set fetched_at = fetched_at - interval '4 hours'");
		forgetCache();
	}

	private void forgetCache() {
		this.redis.delete(this.redis.keys("weather:*"));
	}

	private static List<ForecastDay> days(String tempMax) {
		return List.of(day(TODAY, tempMax), day(TODAY.plusDays(1), tempMax));
	}

	private static ForecastDay day(LocalDate date, String tempMax) {
		return new ForecastDay(date, new BigDecimal("20.7"), new BigDecimal(tempMax), null, 75, new BigDecimal("10.4"),
				89);
	}

}
