package lk.agritech.connect.weather.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.weather.internal.domain.Forecast;
import lk.agritech.connect.weather.internal.domain.ForecastDay;
import lk.agritech.connect.weather.internal.domain.ForecastRules;
import lk.agritech.connect.weather.internal.domain.WeatherPoint;

import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves and reads forecasts (ATC-032) with plain SQL. The SQL text is fixed and every
 * value is a named parameter.
 */
@Repository
public class ForecastQueries {

	private static final String SAVE_DAY = """
			insert into weather_forecasts (grid_key, latitude, longitude, source, forecast_date, temp_min_c,
			    temp_max_c, rain_mm, rain_probability_pct, wind_kmh, humidity_pct, fetched_at)
			values (:gridKey, :latitude, :longitude, :source, :date, :tempMin, :tempMax, :rain, :rainProbability,
			    :wind, :humidity, :fetchedAt)
			on conflict (grid_key, forecast_date, source) do update
			set latitude = excluded.latitude,
			    longitude = excluded.longitude,
			    temp_min_c = excluded.temp_min_c,
			    temp_max_c = excluded.temp_max_c,
			    rain_mm = excluded.rain_mm,
			    rain_probability_pct = excluded.rain_probability_pct,
			    wind_kmh = excluded.wind_kmh,
			    humidity_pct = excluded.humidity_pct,
			    fetched_at = excluded.fetched_at
			""";

	/** Only the rows of the newest fetch, so two forecasts are never mixed. */
	private static final String SELECT_NEWEST = """
			select forecast_date, temp_min_c, temp_max_c, rain_mm, rain_probability_pct, wind_kmh, humidity_pct,
			       fetched_at
			from weather_forecasts
			where grid_key = :gridKey
			  and source = :source
			  and fetched_at = (select max(newest.fetched_at)
			                    from weather_forecasts newest
			                    where newest.grid_key = :gridKey and newest.source = :source)
			order by forecast_date
			""";

	private static final String SELECT_LAST_FETCHES = """
			select grid_key, max(fetched_at) as fetched_at
			from weather_forecasts
			where source = :source
			group by grid_key
			""";

	private final JdbcClient jdbc;

	ForecastQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The newest saved forecast of a grid square, with all its days. */
	public Optional<Forecast> findNewest(String gridKey) {
		List<Row> rows = this.jdbc.sql(SELECT_NEWEST)
			.param("gridKey", gridKey)
			.param("source", ForecastRules.SOURCE)
			.query((row, number) -> toRow(row))
			.list();
		if (rows.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(new Forecast(rows.get(0).fetchedAt(), rows.stream().map(Row::day).toList()));
	}

	/** When the newest forecast of each grid square was fetched (ATC-094). */
	public Map<String, Instant> findLastFetches() {
		Map<String, Instant> lastFetches = new HashMap<>();
		this.jdbc.sql(SELECT_LAST_FETCHES)
			.param("source", ForecastRules.SOURCE)
			.query((RowCallbackHandler) (row) -> lastFetches.put(row.getString("grid_key"),
					row.getObject("fetched_at", OffsetDateTime.class).toInstant()));
		return lastFetches;
	}

	/** Saves every day, or none of them. A day that is already saved is updated. */
	@Transactional
	public void save(WeatherPoint point, Forecast forecast) {
		for (ForecastDay day : forecast.days()) {
			this.jdbc.sql(SAVE_DAY)
				.param("gridKey", point.gridKey())
				.param("latitude", point.latitude())
				.param("longitude", point.longitude())
				.param("source", ForecastRules.SOURCE)
				.param("date", day.date())
				.param("tempMin", day.tempMinC())
				.param("tempMax", day.tempMaxC())
				.param("rain", day.rainMm())
				.param("rainProbability", day.rainProbabilityPct())
				.param("wind", day.windKmh())
				.param("humidity", day.humidityPct())
				.param("fetchedAt", forecast.fetchedAt().atOffset(ZoneOffset.UTC))
				.update();
		}
	}

	private static Row toRow(ResultSet row) throws SQLException {
		ForecastDay day = new ForecastDay(row.getObject("forecast_date", LocalDate.class),
				row.getBigDecimal("temp_min_c"), row.getBigDecimal("temp_max_c"), row.getBigDecimal("rain_mm"),
				row.getObject("rain_probability_pct", Integer.class), row.getBigDecimal("wind_kmh"),
				row.getObject("humidity_pct", Integer.class));
		return new Row(row.getObject("fetched_at", OffsetDateTime.class).toInstant(), day);
	}

	private record Row(Instant fetchedAt, ForecastDay day) {

	}

}
