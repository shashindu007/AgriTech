package lk.agritech.connect.weather.internal.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.weather.internal.domain.DistrictTown;
import lk.agritech.connect.weather.internal.domain.ForecastDay;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Reading Open-Meteo's answers (ATC-032), without calling the real service.
 */
class OpenMeteoClientTests {

	private static final String BASE_URL = "https://weather.test";

	private final RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	@Test
	void readsEveryFieldOfEachDay() {
		answer("""
				{"latitude": 7.27, "daily_units": {"precipitation_sum": "mm"}, "daily": {
				  "time": ["2026-12-20", "2026-12-21"],
				  "temperature_2m_min": [20.7, 20.6], "temperature_2m_max": [25.3, 24.2],
				  "precipitation_sum": [2.70, 11.10], "precipitation_probability_max": [75, 69],
				  "wind_speed_10m_max": [10.4, 9.0], "relative_humidity_2m_mean": [89, 94]}}
				""");

		List<ForecastDay> days = fetch("");

		assertThat(days).hasSize(2);
		ForecastDay first = days.get(0);
		assertThat(first.date()).isEqualTo(LocalDate.of(2026, 12, 20));
		assertThat(first.tempMinC()).isEqualByComparingTo("20.7");
		assertThat(first.tempMaxC()).isEqualByComparingTo("25.3");
		assertThat(first.rainMm()).isEqualByComparingTo("2.7");
		assertThat(first.rainProbabilityPct()).isEqualTo(75);
		assertThat(first.windKmh()).isEqualByComparingTo("10.4");
		assertThat(first.humidityPct()).isEqualTo(89);
	}

	@Test
	void asksForTheExactPointInSriLankaTimeAndOurUnits() {
		this.server.expect(requestTo(Matchers.startsWith(BASE_URL + "/v1/forecast?")))
			.andExpect(queryParam("latitude", "6.97078"))
			.andExpect(queryParam("longitude", "80.78286"))
			.andExpect(queryParam("timezone", "Asia/Colombo"))
			.andExpect(queryParam("forecast_days", "7"))
			.andExpect(queryParam("wind_speed_unit", "kmh"))
			.andExpect(requestTo(Matchers.not(Matchers.containsString("apikey"))))
			.andRespond(withSuccess(ONE_DAY, MediaType.APPLICATION_JSON));

		new OpenMeteoClient(this.builder, "").fetchDays(DistrictTown.NUWARA_ELIYA.point());

		this.server.verify();
	}

	@Test
	void sendsTheKeyOfAPaidPlan() {
		this.server.expect(queryParam("apikey", "paid-key"))
			.andRespond(withSuccess(ONE_DAY, MediaType.APPLICATION_JSON));

		fetch("paid-key");

		this.server.verify();
	}

	@Test
	void missingValuesStayEmptyAndAreNeverZero() {
		// No wind field at all, and no rain value for the day
		answer("""
				{"daily": {"time": ["2026-12-20"], "temperature_2m_max": [25.3], "precipitation_sum": [null]}}
				""");

		ForecastDay day = fetch("").get(0);

		assertThat(day.tempMaxC()).isEqualByComparingTo("25.3");
		assertThat(day.rainMm()).isNull();
		assertThat(day.windKmh()).isNull();
		assertThat(day.rainProbabilityPct()).isNull();
		assertThat(day.humidityPct()).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"daily\": {}}", "{\"daily\": {\"time\": []}}",
			"{\"daily\": {\"time\": [\"2026-12-20\"], \"temperature_2m_max\": [null]}}",
			"{\"daily\": {\"time\": [\"2026-12-20\", \"2026-12-21\"], \"temperature_2m_max\": [25.3]}}",
			"this is not json" })
	void anAnswerThatIsNotAForecastIsAFailure(String body) {
		answer(body);

		assertThatExceptionOfType(WeatherSourceException.class).isThrownBy(() -> fetch(""));
	}

	@ParameterizedTest
	@ValueSource(ints = { 400, 429, 500, 503 })
	void anErrorAnswerIsAFailure(int status) {
		this.server.expect(requestTo(Matchers.startsWith(BASE_URL)))
			.andRespond(withStatus(HttpStatus.valueOf(status)).contentType(MediaType.APPLICATION_JSON)
				.body("{\"error\": true, \"reason\": \"test\"}"));

		assertThatExceptionOfType(WeatherSourceException.class).isThrownBy(() -> fetch(""));
	}

	@ParameterizedTest
	@ValueSource(ints = { 401, 429, 500 })
	void anErrorAnswerSaysTheStatusButNotTheKey(int status) {
		this.server.expect(queryParam("apikey", "paid-key"))
			.andRespond(withStatus(HttpStatus.valueOf(status)).contentType(MediaType.APPLICATION_JSON)
				.body("{\"error\": true, \"reason\": \"test\"}"));

		assertThatExceptionOfType(WeatherSourceException.class).isThrownBy(() -> fetch("paid-key"))
			// Not the answer body either: it is the other service's text, not ours to log
			.satisfies((ex) -> assertThat(ex.getMessage()).isEqualTo("Open-Meteo answered HTTP " + status))
			.satisfies(OpenMeteoClientTests::hasNoKey);
	}

	@Test
	void aServiceThatDoesNotAnswerIsAFailureWithoutTheKey() throws IOException {
		// Accepts the connection but never answers
		try (ServerSocket silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			OpenMeteoClient client = clientFor(silent.getLocalPort());

			assertThatExceptionOfType(WeatherSourceException.class)
				.isThrownBy(() -> client.fetchDays(DistrictTown.KANDY.point()))
				.satisfies((ex) -> assertThat(ex.getMessage())
					.isEqualTo("Open-Meteo request failed: HttpTimeoutException"))
				.satisfies(OpenMeteoClientTests::hasNoKey);
		}
	}

	@Test
	void aServiceThatCannotBeReachedIsAFailureWithoutTheKey() throws IOException {
		int closedPort;
		try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			closedPort = socket.getLocalPort();
		}
		OpenMeteoClient client = clientFor(closedPort);

		assertThatExceptionOfType(WeatherSourceException.class)
			.isThrownBy(() -> client.fetchDays(DistrictTown.KANDY.point()))
			.satisfies((ex) -> assertThat(ex.getMessage()).startsWith("Open-Meteo request failed: ")
				.doesNotContain("localhost"))
			.satisfies(OpenMeteoClientTests::hasNoKey);
	}

	private static OpenMeteoClient clientFor(int port) {
		RestClient.Builder local = RestClient.builder()
			.baseUrl("http://localhost:" + port)
			.requestFactory(OpenMeteoClient.requestFactory(Duration.ofMillis(500), Duration.ofMillis(200)));
		return new OpenMeteoClient(local, "paid-key");
	}

	/**
	 * The key must not reach the logs or Sentry: not in the message, and not in any
	 * cause, because a logged exception prints its whole chain.
	 */
	private static void hasNoKey(Throwable ex) {
		for (Throwable current = ex; current != null; current = current.getCause()) {
			assertThat(current.toString()).doesNotContain("paid-key").doesNotContain("apikey");
		}
	}

	private static final String ONE_DAY = """
			{"daily": {"time": ["2026-12-20"], "temperature_2m_max": [19.0]}}
			""";

	private void answer(String body) {
		this.server.expect(requestTo(Matchers.startsWith(BASE_URL)))
			.andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
	}

	private List<ForecastDay> fetch(String apiKey) {
		return new OpenMeteoClient(this.builder, apiKey).fetchDays(DistrictTown.KANDY.point());
	}

}
