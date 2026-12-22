package lk.agritech.connect.weather.internal.client;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import lk.agritech.connect.weather.internal.domain.ForecastDay;
import lk.agritech.connect.weather.internal.domain.ForecastRules;
import lk.agritech.connect.weather.internal.domain.WeatherPoint;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;

/**
 * Asks Open-Meteo for a daily forecast (https://open-meteo.com/en/docs). Short timeouts,
 * because a farmer is waiting for the page. Terms and limits: {@code docs/weather.md}.
 */
@Component
public class OpenMeteoClient {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);

	/**
	 * For the whole answer. A normal one took 2 to 4 seconds from Sri Lanka (Dec 2026).
	 */
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(8);

	private static final String DAILY_FIELDS = "temperature_2m_min,temperature_2m_max,precipitation_sum,"
			+ "precipitation_probability_max,wind_speed_10m_max,relative_humidity_2m_mean";

	private final RestClient http;

	private final String apiKey;

	@Autowired
	public OpenMeteoClient(@Value("${agritech.weather.open-meteo.base-url}") String baseUrl,
			@Value("${agritech.weather.open-meteo.api-key:}") String apiKey) {
		this(RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory(CONNECT_TIMEOUT, READ_TIMEOUT)),
				apiKey);
	}

	OpenMeteoClient(RestClient.Builder http, String apiKey) {
		this.http = http.build();
		this.apiKey = apiKey;
	}

	static JdkClientHttpRequestFactory requestFactory(Duration connectTimeout, Duration readTimeout) {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(connectTimeout).build());
		factory.setReadTimeout(readTimeout);
		return factory;
	}

	/**
	 * The forecast for the next {@link ForecastRules#DAYS} days, today first.
	 * @throws WeatherSourceException when Open-Meteo cannot be reached, answers with an
	 * error or sends something that is not a forecast
	 */
	public List<ForecastDay> fetchDays(WeatherPoint point) {
		OpenMeteoReply reply;
		try {
			reply = this.http.get().uri((uri) -> forecastUri(uri, point)).retrieve().body(OpenMeteoReply.class);
		}
		catch (RestClientResponseException ex) {
			throw new WeatherSourceException("Open-Meteo answered HTTP " + ex.getStatusCode().value(), ex);
		}
		catch (RestClientException ex) {
			throw new WeatherSourceException("Open-Meteo request failed: " + reason(ex), ex);
		}
		return toDays(reply);
	}

	/**
	 * The kind of failure, for example {@code HttpTimeoutException}. Our own words, not
	 * the library's message: that can hold the request URL (with a paid plan, the API
	 * key) or the answer body, and the message goes to the logs.
	 */
	private static String reason(RestClientException ex) {
		Throwable cause = NestedExceptionUtils.getMostSpecificCause(ex);
		return cause.getClass().getSimpleName();
	}

	private URI forecastUri(UriBuilder uri, WeatherPoint point) {
		uri.path("/v1/forecast")
			.queryParam("latitude", point.latitude().toPlainString())
			.queryParam("longitude", point.longitude().toPlainString())
			.queryParam("daily", DAILY_FIELDS)
			.queryParam("timezone", ForecastRules.SRI_LANKA.getId())
			.queryParam("forecast_days", ForecastRules.DAYS)
			// The units we store and show, also if Open-Meteo changes its defaults
			.queryParam("temperature_unit", "celsius")
			.queryParam("wind_speed_unit", "kmh")
			.queryParam("precipitation_unit", "mm");
		if (StringUtils.hasText(this.apiKey)) {
			uri.queryParam("apikey", this.apiKey);
		}
		return uri.build();
	}

	private static List<ForecastDay> toDays(OpenMeteoReply reply) {
		if (reply == null || reply.daily() == null || reply.daily().time() == null) {
			throw new WeatherSourceException("Open-Meteo sent no daily forecast");
		}
		OpenMeteoReply.Daily daily = reply.daily();
		if (hasNoValues(daily)) {
			throw new WeatherSourceException("Open-Meteo sent a forecast without values");
		}
		int size = daily.time().size();
		List<ForecastDay> days = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			days.add(new ForecastDay(daily.time().get(i), value(daily.tempMin(), i, size),
					value(daily.tempMax(), i, size), value(daily.rain(), i, size),
					percent(value(daily.rainProbability(), i, size)), value(daily.wind(), i, size),
					percent(value(daily.humidity(), i, size))));
		}
		return days;
	}

	private static boolean hasNoValues(OpenMeteoReply.Daily daily) {
		return Stream
			.of(daily.tempMin(), daily.tempMax(), daily.rain(), daily.rainProbability(), daily.wind(), daily.humidity())
			.filter(Objects::nonNull)
			.flatMap(List::stream)
			.allMatch(Objects::isNull);
	}

	/** One value, or {@code null} when the source does not give this field. */
	private static BigDecimal value(List<BigDecimal> values, int index, int size) {
		if (values == null) {
			return null;
		}
		if (values.size() != size) {
			// We cannot tell which value belongs to which day
			throw new WeatherSourceException("Open-Meteo sent a different number of days and values");
		}
		return values.get(index);
	}

	private static Integer percent(BigDecimal value) {
		return (value != null) ? value.setScale(0, RoundingMode.HALF_UP).intValue() : null;
	}

}
