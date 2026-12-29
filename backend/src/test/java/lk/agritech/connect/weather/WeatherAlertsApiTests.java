package lk.agritech.connect.weather;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.crops.CropCyclesApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import lk.agritech.connect.weather.internal.client.OpenMeteoClient;
import lk.agritech.connect.weather.internal.client.WeatherSourceException;
import lk.agritech.connect.weather.internal.domain.DistrictTown;
import lk.agritech.connect.weather.internal.domain.ForecastDay;
import lk.agritech.connect.weather.internal.job.WeatherAlertJob;
import lk.agritech.connect.weather.internal.repository.AlertQueries;
import lk.agritech.connect.weather.internal.service.AlertNotificationService;
import org.jobrunr.storage.StorageProvider;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.transaction.PlatformTransactionManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Weather alerts (ATC-034) from the hourly job to the farmer: real tokens, database and
 * Valkey. Only Open-Meteo is replaced. Made-up weather, crops and people.
 */
@IntegrationTest
@AutoConfigureMockMvc
class WeatherAlertsApiTests {

	private static final String PATH = "/api/weather/alerts";

	private static final int KANDY = 4;

	private static final int GALLE = 7;

	private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Colombo"));

	@MockitoBean
	private OpenMeteoClient source;

	@Autowired
	private WeatherAlertJob job;

	@Autowired
	private StorageProvider jobs;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private StringRedisTemplate redis;

	@Autowired
	private AlertQueries alertQueries;

	@Autowired
	private CropCyclesApi cropCycles;

	@Autowired
	private FarmsApi farmsApi;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private FarmsTestData farms;

	private long me;

	private long myFarm;

	private long myPlot;

	private int beans;

	private long myBeans;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.me = this.farms.farmer();
		this.myFarm = this.farms.farm(this.me, "Hill Farm");
		this.myPlot = this.farms.plot(this.myFarm, "North Field");
		this.beans = crop("Test Beans");
		this.myBeans = cycle(this.myPlot, this.beans);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from weather_alerts");
		this.jdbc.update("delete from weather_alert_rules where crop_stage is not null");
		this.jdbc.update("update weather_alert_rules set is_active = (condition = 'HEAVY_RAIN')");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
		forgetForecast();
	}

	@Test
	void theJobIsPlannedOnceAndNothingRunsDuringTests() {
		assertThat(this.jobs.getRecurringJobs()).extracting((planned) -> planned.getId())
			.containsOnlyOnce(WeatherAlertJob.ID);
		assertThat(this.jobs.getBackgroundJobServers()).isEmpty();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(PATH).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersHaveAlerts(String role) {
		String token = this.issuer.issue(this.me, Set.of(role)).value();

		assertThat(this.mvc.get().uri(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange())
			.hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void heavyRainIsShownWithItsValueSourceAndCrop() {
		check("0", "62.5", "0");

		MvcTestResult result = list(this.me);

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.length()").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$[0].forecastDate").isEqualTo(TODAY.plusDays(1).toString());
		assertThat(result).bodyJson().extractingPath("$[0].condition").isEqualTo("HEAVY_RAIN");
		assertThat(result).bodyJson().extractingPath("$[0].messageEn").isEqualTo("Risk of heavy rain");
		assertThat(result).bodyJson().extractingPath("$[0].messageTa").isNull();
		assertThat(result).bodyJson().extractingPath("$[0].forecastValue").isEqualTo(62.5);
		assertThat(result).bodyJson().extractingPath("$[0].districtId").isEqualTo(KANDY);
		assertThat(result).bodyJson().extractingPath("$[0].source").isEqualTo("OPEN_METEO");
		assertThat(result).bodyJson().extractingPath("$[0].fetchedAt").isNotNull();
		assertThat(result).bodyJson().extractingPath("$[0].crops[0].crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$[0].crops[0].plotName").isEqualTo("North Field");
	}

	@Test
	void cropsWithTheSameRiskAreOneEntryAndTheSourceIsAskedOnce() {
		cycle(this.farms.plot(this.myFarm, "South Field"), crop("Test Carrot"));

		check("62.5", "0", "0");

		assertThat(alertCount(this.me)).isEqualTo(1);
		assertThat(list(this.me)).bodyJson().extractingPath("$[0].crops.length()").isEqualTo(2);
		verify(this.source, times(1)).fetchDays(any());
	}

	@Test
	void anAlertSaysWhichPlaceItIsFor() {
		check("62.5", "0", "0");
		assertThat(list(this.me)).bodyJson().extractingPath("$[0].place.kind").isEqualTo("DISTRICT_TOWN");

		// One pin serves the small plots beside it
		pin(this.myPlot, 80.6417);
		cycle(this.farms.plot(this.myFarm, "Three Perches"), this.beans);
		check("62.5", "0", "0");

		MvcTestResult result = list(this.me);
		assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$[0].place.kind").isEqualTo("PLOT");
		assertThat(result).bodyJson().extractingPath("$[0].crops.length()").isEqualTo(2);
		assertThat(result).bodyText().doesNotContain("80.64");

		// Too far away to share a forecast
		pin(this.farms.plot(this.myFarm, "Far Field"), 80.9);
		cycle(this.jdbc.queryForObject("select id from plots where name = 'Far Field'", Long.class), this.beans);
		check("62.5", "0", "0");
		assertThat(alertCount(this.me)).isEqualTo(2);
	}

	@Test
	void aSecondRunMakesNoSecondAlertAndUpdatesTheValue() {
		check("62.5", "0", "0");
		check("80", "0", "0");

		assertThat(this.jdbc.queryForObject("select count(*) from weather_alerts", Integer.class)).isEqualTo(1);
		assertThat(list(this.me)).bodyJson().extractingPath("$[0].forecastValue").isEqualTo(80.0);
	}

	@Test
	void anAlertGoesAwayWithTheRiskAndComesBackWithIt() {
		check("62.5", "0", "0");
		check("3", "0", "0");
		assertThat(alertCount(this.me)).isZero();

		check("70", "0", "0");
		assertThat(alertCount(this.me)).isEqualTo(1);
		assertThat(this.jdbc.queryForObject("select count(*) from weather_alerts", Integer.class)).isEqualTo(1);
	}

	@Test
	void aMissingValueNeitherRaisesNorTakesBackAnAlert() {
		check(null, "62.5", null);
		assertThat(alertCount(this.me)).isEqualTo(1);

		check(null, null, null);
		assertThat(alertCount(this.me)).isEqualTo(1);
	}

	@Test
	void anOldForecastChangesNothing() {
		check("62.5", "0", "0");
		this.jdbc.update("update weather_forecasts set fetched_at = fetched_at - interval '4 hours', rain_mm = 0");
		forgetCache();
		given(this.source.fetchDays(any())).willThrow(new WeatherSourceException("down"));

		this.job.run();

		assertThat(alertCount(this.me)).isEqualTo(1);
	}

	@Test
	void noForecastAtAllIsNotAFailedJob() {
		given(this.source.fetchDays(any())).willThrow(new WeatherSourceException("down"));

		this.job.run();

		assertThat(alertCount(this.me)).isZero();
	}

	@Test
	void onePlaceThatFailsDoesNotStopTheOthersButTheJobCountsAsFailed() {
		long galleFarm = this.jdbc.queryForObject(
				"insert into farms (farmer_id, name, district_id) values (?, 'Coast Farm', ?) returning id", Long.class,
				this.me, GALLE);
		cycle(this.farms.plot(galleFarm, "Coast Field"), this.beans);
		given(this.source.fetchDays(DistrictTown.KANDY.point())).willThrow(new IllegalArgumentException("a bug"));
		given(this.source.fetchDays(DistrictTown.GALLE.point())).willReturn(days("62.5", "0", "0"));

		assertThatIllegalStateException().isThrownBy(() -> this.job.run()).withMessageContaining("[7.29,80.63]");

		assertThat(alertCount(this.me)).isEqualTo(1);
		assertThat(list(this.me)).bodyJson().extractingPath("$[0].districtId").isEqualTo(GALLE);
	}

	@Test
	void aFinishedCropAndAnArchivedPlotHaveNoAlerts() {
		long otherPlot = this.farms.plot(this.myFarm, "South Field");
		cycle(otherPlot, this.beans);
		check("62.5", "0", "0");

		this.jdbc.update("update crop_cycles set status = 'COMPLETED', current_stage = 'COMPLETED' where id = ?",
				this.myBeans);
		this.jdbc.update("update plots set archived_at = now() where id = ?", otherPlot);
		assertThat(alertCount(this.me)).isZero();

		this.jdbc.update("delete from weather_alerts");
		check("62.5", "0", "0");
		assertThat(this.jdbc.queryForObject("select count(*) from weather_alerts", Integer.class)).isZero();
	}

	@Test
	void aRuleForOneStageFollowsTheStageOfTheCrop() {
		this.jdbc.update("update weather_alert_rules set is_active = false");
		this.jdbc
			.update("""
					insert into weather_alert_rules (crop_id, crop_stage, condition, threshold_value, message_en, message_si)
					values (null, 'FLOWERING', 'HEAVY_RAIN', 20, 'Test', 'Test')
					""");
		check("30", "0", "0");
		assertThat(alertCount(this.me)).isZero();

		this.jdbc.update("update crop_cycles set current_stage = 'FLOWERING'");
		check("30", "0", "0");
		assertThat(alertCount(this.me)).isEqualTo(1);

		this.jdbc.update("update crop_cycles set current_stage = 'HARVESTING'");
		check("30", "0", "0");
		assertThat(alertCount(this.me)).isZero();
	}

	@Test
	void heatAndWindAreOffUntilTheNumbersAreConfirmed() {
		given(this.source.fetchDays(any())).willReturn(List.of(new ForecastDay(TODAY, null, new BigDecimal("45"),
				BigDecimal.ZERO, null, new BigDecimal("120"), null)));
		this.job.run();
		assertThat(alertCount(this.me)).isZero();

		this.jdbc.update("update weather_alert_rules set is_active = true");
		this.job.run();
		assertThat(alertCount(this.me)).isEqualTo(2);

		// Switched off again: the alerts are hidden at once, not at the next run
		this.jdbc.update("update weather_alert_rules set is_active = false");
		assertThat(alertCount(this.me)).isZero();
		this.job.run();
	}

	@Test
	void aDismissedAlertStaysAwayAlsoWhenTheForecastChanges() {
		check("62.5", "0", "0");
		long id = alertId(this.myBeans);

		assertThat(dismiss(this.me, "[" + id + "]")).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(dismiss(this.me, "[" + id + "]")).hasStatus(HttpStatus.NO_CONTENT);
		check("90", "0", "0");

		assertThat(alertCount(this.me)).isZero();
	}

	@Test
	void anotherFarmersAlertIsNotFoundAndNothingIsHidden() {
		long them = this.farms.farmer();
		long theirBeans = cycle(this.farms.plot(this.farms.farm(them, "Other Farm"), "Other Field"), this.beans);
		check("62.5", "0", "0");

		String both = "[" + alertId(this.myBeans) + "," + alertId(theirBeans) + "]";

		assertThat(dismiss(this.me, both)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(alertCount(this.me)).isEqualTo(1);
		assertThat(alertCount(them)).isEqualTo(1);
		assertThat(dismiss(this.farms.farmer(), both)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@ParameterizedTest
	@ValueSource(strings = { "null", "[]", "[null]" })
	void dismissNeedsAnAlert(String ids) {
		assertThat(dismiss(this.me, ids)).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.code")
			.isEqualTo("VALIDATION_FAILED");
	}

	@Test
	void theFarmerIsToldOnceAlsoWhenTheForecastGoesUpAndDown() {
		cycle(this.farms.plot(this.myFarm, "South Field"), crop("Test Carrot"));

		check("51", "0", "0");
		check("51", "0", "0");
		check("49", "0", "0");
		check("51", "0", "0");

		MvcTestResult result = notifications(this.me);
		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.totalItems").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.items[0].type").isEqualTo("WEATHER_ALERT");
		assertThat(result).bodyJson()
			.extractingPath("$.items[0].link")
			.isEqualTo("/weather?plotId=" + this.myPlot + "&alert=HEAVY_RAIN:" + TODAY);
		assertThat(result).bodyJson().extractingPath("$.items[0].params.farm").isEqualTo("Hill Farm");
		assertThat(result).bodyJson().extractingPath("$.items[0].params.moreCrops").isEqualTo("1");
		assertThat(notificationCount(this.farms.farmer())).isZero();
	}

	@Test
	void aHiddenAlertGivesNoMessage() {
		check("62.5", "0", "0");
		dismiss(this.me, "[" + alertId(this.myBeans) + "]");
		this.jdbc.update("delete from notifications");

		check("70", "0", "0");

		assertThat(notificationCount(this.me)).isZero();
	}

	@Test
	void aMessageThatFailsDeletesNothingAndIsSentByTheNextRun() {
		check("62.5", "0", "0");
		this.jdbc.update("delete from notifications");
		NotificationsApi failing = mock(NotificationsApi.class);
		given(failing.send(any())).willThrow(new IllegalArgumentException("made-up problem"));
		AlertNotificationService broken = new AlertNotificationService(this.alertQueries, this.cropCycles,
				this.farmsApi, failing, this.transactionManager);

		assertThatIllegalStateException().isThrownBy(broken::sendNew);

		assertThat(notificationCount(this.me)).isZero();
		assertThat(alertCount(this.me)).isEqualTo(1);
		assertThat(this.jdbc.queryForObject("select count(*) from crop_cycles", Integer.class)).isEqualTo(1);
		assertThat(this.jdbc.queryForObject("select count(*) from plots", Integer.class)).isEqualTo(1);

		this.job.run();
		assertThat(notificationCount(this.me)).isEqualTo(1);
	}

	private MvcTestResult notifications(long userId) {
		return this.mvc.get()
			.uri("/api/notifications/notifications")
			.header(HttpHeaders.AUTHORIZATION, bearer(userId))
			.exchange();
	}

	private int notificationCount(long userId) {
		Integer count = JsonPath.read(body(notifications(userId)), "$.totalItems");
		return count;
	}

	private void pin(long plotId, double longitude) {
		this.jdbc.update("update plots set location = st_setsrid(st_makepoint(?, 7.2917), 4326) where id = ?",
				longitude, plotId);
	}

	/** A new forecast with this rain for today and the next two days, then the job. */
	private void check(String today, String tomorrow, String dayAfter) {
		forgetForecast();
		given(this.source.fetchDays(any())).willReturn(days(today, tomorrow, dayAfter));
		this.job.run();
	}

	private static List<ForecastDay> days(String today, String tomorrow, String dayAfter) {
		return List.of(day(TODAY, today), day(TODAY.plusDays(1), tomorrow), day(TODAY.plusDays(2), dayAfter),
				day(TODAY.plusDays(3), "200"));
	}

	private static ForecastDay day(LocalDate date, String rainMm) {
		return new ForecastDay(date, new BigDecimal("20.7"), new BigDecimal("28"),
				(rainMm != null) ? new BigDecimal(rainMm) : null, 75, new BigDecimal("10.4"), 89);
	}

	private void forgetForecast() {
		this.jdbc.update("delete from weather_forecasts");
		forgetCache();
	}

	private void forgetCache() {
		this.redis.delete(this.redis.keys("weather:*"));
	}

	private int crop(String name) {
		return this.jdbc.queryForObject(
				"insert into crops (name_en, name_si, category) values (?, 'පරීක්ෂණ', 'VEGETABLE') returning id",
				Integer.class, name);
	}

	private long cycle(long plotId, int cropId) {
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date, current_stage)
				values (?, ?, ?, ?, 'GROWING') returning id
				""", Long.class, plotId, cropId, TODAY.minusDays(30), TODAY.plusDays(60));
	}

	private long alertId(long cycleId) {
		return this.jdbc.queryForObject("select id from weather_alerts where crop_cycle_id = ?", Long.class, cycleId);
	}

	private int alertCount(long farmerId) {
		MvcTestResult result = list(farmerId);
		assertThat(result).hasStatusOk();
		Integer count = JsonPath.read(body(result), "$.length()");
		return count;
	}

	private static String body(MvcTestResult result) {
		return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
	}

	private MvcTestResult list(long farmerId) {
		return this.mvc.get().uri(PATH).header(HttpHeaders.AUTHORIZATION, bearer(farmerId)).exchange();
	}

	private MvcTestResult dismiss(long farmerId, String ids) {
		return this.mvc.post()
			.uri(PATH + "/dismiss")
			.header(HttpHeaders.AUTHORIZATION, bearer(farmerId))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"alertIds\": " + ids + "}")
			.exchange();
	}

	private String bearer(long farmerId) {
		return "Bearer " + this.issuer.issue(farmerId, Set.of("FARMER")).value();
	}

}
