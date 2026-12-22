package lk.agritech.connect.weather.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.weather.internal.client.OpenMeteoClient;
import lk.agritech.connect.weather.internal.client.WeatherSourceException;
import lk.agritech.connect.weather.internal.domain.DistrictTown;
import lk.agritech.connect.weather.internal.domain.Forecast;
import lk.agritech.connect.weather.internal.domain.ForecastRules;
import lk.agritech.connect.weather.internal.domain.WeatherPoint;
import lk.agritech.connect.weather.internal.repository.ForecastQueries;
import lk.agritech.connect.weather.internal.web.dto.ForecastResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The weather forecast of a district's main town (ATC-032). Looks in Valkey, then in the
 * database, and only then asks Open-Meteo. When Open-Meteo fails, the last saved forecast
 * is returned and marked as old.
 * <p>
 * Not {@code @Transactional} on purpose: no database connection is held while we wait for
 * Open-Meteo.
 */
@Service
public class ForecastService {

	private static final Logger log = LoggerFactory.getLogger(ForecastService.class);

	private final ForecastCache cache;

	private final ForecastQueries queries;

	private final OpenMeteoClient source;

	private final Clock clock;

	@Autowired
	public ForecastService(ForecastCache cache, ForecastQueries queries, OpenMeteoClient source) {
		this(cache, queries, source, Clock.systemUTC());
	}

	ForecastService(ForecastCache cache, ForecastQueries queries, OpenMeteoClient source, Clock clock) {
		this.cache = cache;
		this.queries = queries;
		this.source = source;
		this.clock = clock;
	}

	/**
	 * The forecast from today on.
	 * @throws NotFoundException when the district does not exist
	 * @throws ApiException {@code SERVICE_UNAVAILABLE} when Open-Meteo fails and no
	 * usable forecast is saved
	 */
	public ForecastResponse forDistrict(int districtId) {
		WeatherPoint point = DistrictTown.ofDistrict(districtId)
			.orElseThrow(() -> new NotFoundException("District"))
			.point();
		String gridKey = point.gridKey();
		Instant now = this.clock.instant();

		Optional<Forecast> cached = this.cache.find(gridKey).filter((forecast) -> ForecastRules.isFresh(forecast, now));
		if (cached.isPresent()) {
			return response(districtId, cached.get(), false);
		}

		Optional<Forecast> saved = this.queries.findNewest(gridKey)
			.map((forecast) -> ForecastRules.fromToday(forecast, now))
			.filter((forecast) -> !forecast.days().isEmpty());
		if (saved.isPresent() && ForecastRules.isFresh(saved.get(), now)) {
			keepCopy(gridKey, saved.get(), now);
			return response(districtId, saved.get(), false);
		}

		if (this.cache.isPaused(gridKey)) {
			return oldForecast(districtId, saved);
		}
		boolean claimed = this.cache.startRefresh(gridKey);
		if (!claimed && saved.isPresent()) {
			return oldForecast(districtId, saved);
		}
		try {
			return response(districtId, refresh(point), false);
		}
		catch (WeatherSourceException ex) {
			// A safe message: the client leaves out the URL, the API key and the answer
			log.warn("No new forecast for {}: {}", gridKey, ex.getMessage());
			this.cache.pause(gridKey);
			return oldForecast(districtId, saved);
		}
		finally {
			if (claimed) {
				this.cache.endRefresh(gridKey);
			}
		}
	}

	private Forecast refresh(WeatherPoint point) {
		// Whole seconds, so the database and the cache keep exactly the same time
		Instant fetchedAt = this.clock.instant().truncatedTo(ChronoUnit.SECONDS);
		Forecast forecast = new Forecast(fetchedAt, this.source.fetchDays(point));
		this.queries.save(point, forecast);
		keepCopy(point.gridKey(), forecast, fetchedAt);
		return forecast;
	}

	private void keepCopy(String gridKey, Forecast forecast, Instant now) {
		this.cache.put(gridKey, forecast, Duration.between(now, forecast.fetchedAt().plus(ForecastRules.FRESH_FOR)));
	}

	private ForecastResponse oldForecast(int districtId, Optional<Forecast> saved) {
		return saved.map((forecast) -> response(districtId, forecast, true))
			.orElseThrow(() -> new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
					"The weather service is not available now. Please try again in a few minutes."));
	}

	private ForecastResponse response(int districtId, Forecast forecast, boolean stale) {
		// A copy cached before midnight still has yesterday in it
		return ForecastResponse.of(districtId, ForecastRules.fromToday(forecast, this.clock.instant()), stale);
	}

}
