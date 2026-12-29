package lk.agritech.connect.weather.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.PlotPlace;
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
import lk.agritech.connect.weather.internal.web.dto.ForecastPlace;
import lk.agritech.connect.weather.internal.web.dto.ForecastResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The weather forecast of a district's main town (ATC-032), a plot or a point on the map
 * (ATC-031). Looks in Valkey, then in the database, and only then asks Open-Meteo. When
 * Open-Meteo fails, the last saved forecast is returned and marked as old.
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

	private final FarmsApi farms;

	private final Clock clock;

	@Autowired
	public ForecastService(ForecastCache cache, ForecastQueries queries, OpenMeteoClient source, FarmsApi farms) {
		this(cache, queries, source, farms, Clock.systemUTC());
	}

	ForecastService(ForecastCache cache, ForecastQueries queries, OpenMeteoClient source, FarmsApi farms, Clock clock) {
		this.cache = cache;
		this.queries = queries;
		this.source = source;
		this.farms = farms;
		this.clock = clock;
	}

	/**
	 * The forecast of the main town of a district, from today on.
	 * @throws NotFoundException when the district does not exist
	 * @throws ApiException {@code SERVICE_UNAVAILABLE} when Open-Meteo fails and no
	 * usable forecast is saved
	 */
	public ForecastResponse forDistrict(int districtId) {
		return response(districtId, ForecastPlace.districtTown(), forPoint(townOf(districtId)));
	}

	/**
	 * The forecast for one of the farmer's plots (ATC-031): of its own place, else of
	 * another plot on the farm, else of the main town of the district.
	 * @throws NotFoundException when the plot is not this farmer's, or was removed
	 * @throws ApiException as in {@link #forDistrict}
	 */
	public ForecastResponse forPlot(long plotId, long ownerId) {
		PlotPlace plot = this.farms.findOwnedPlot(plotId, ownerId)
			.map((owned) -> this.farms.findPlotPlaces(List.of(owned.id())).get(owned.id()))
			.orElseThrow(() -> new NotFoundException("Plot"));
		return response((int) plot.districtId(), ForecastPlace.of(plot), forPoint(pointOf(plot)));
	}

	/**
	 * The forecast for a point on the map (ATC-031). The point is not saved for the user.
	 * @throws ApiException {@code TOO_MANY_REQUESTS} after too many points in one hour,
	 * or as in {@link #forDistrict}
	 */
	public ForecastResponse forMapPoint(BigDecimal latitude, BigDecimal longitude, long userId) {
		if (!this.cache.allowMapPoint(userId)) {
			throw new ApiException(ErrorCode.TOO_MANY_REQUESTS,
					"You asked for many places in a short time. Please try again in an hour.");
		}
		return response(null, ForecastPlace.mapPoint(), forPoint(WeatherPoint.near(latitude, longitude)));
	}

	private static WeatherPoint townOf(int districtId) {
		return DistrictTown.ofDistrict(districtId).orElseThrow(() -> new NotFoundException("District")).point();
	}

	/**
	 * Where to ask the weather of a plot: the place that stands for it, else the town.
	 */
	static WeatherPoint pointOf(PlotPlace plot) {
		return (plot.location() != null) ? WeatherPoint.near(plot.location().latitude(), plot.location().longitude())
				: townOf(plot.districtId());
	}

	/**
	 * The forecast for a point, from today on, also for the weather alerts.
	 * @throws ApiException as in {@link #forDistrict}
	 */
	Found forPoint(WeatherPoint point) {
		String gridKey = point.gridKey();
		Instant now = this.clock.instant();

		Optional<Forecast> cached = this.cache.find(gridKey).filter((forecast) -> ForecastRules.isFresh(forecast, now));
		if (cached.isPresent()) {
			return new Found(cached.get(), false);
		}

		Optional<Forecast> saved = this.queries.findNewest(gridKey)
			.map((forecast) -> ForecastRules.fromToday(forecast, now))
			.filter((forecast) -> !forecast.days().isEmpty());
		if (saved.isPresent() && ForecastRules.isFresh(saved.get(), now)) {
			keepCopy(gridKey, saved.get(), now);
			return new Found(saved.get(), false);
		}

		if (this.cache.isPaused(gridKey)) {
			return oldForecast(saved);
		}
		boolean claimed = this.cache.startRefresh(gridKey);
		if (!claimed && saved.isPresent()) {
			return oldForecast(saved);
		}
		try {
			return new Found(refresh(point), false);
		}
		catch (WeatherSourceException ex) {
			// A safe message: the client leaves out the URL, the API key and the answer.
			// The square is about 1 km, never the exact place.
			log.warn("No new forecast for {}: {}", gridKey, ex.getMessage());
			this.cache.pause(gridKey);
			return oldForecast(saved);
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

	private static Found oldForecast(Optional<Forecast> saved) {
		return saved.map((forecast) -> new Found(forecast, true))
			.orElseThrow(() -> new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
					"The weather service is not available now. Please try again in a few minutes."));
	}

	private ForecastResponse response(Integer districtId, ForecastPlace place, Found found) {
		// A copy cached before midnight still has yesterday in it
		return ForecastResponse.of(districtId, place, ForecastRules.fromToday(found.forecast(), this.clock.instant()),
				found.stale());
	}

	/** A forecast, and whether a newer one could not be loaded. */
	record Found(Forecast forecast, boolean stale) {

	}

}
