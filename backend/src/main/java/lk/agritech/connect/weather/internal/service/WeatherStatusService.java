package lk.agritech.connect.weather.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lk.agritech.connect.weather.internal.domain.DistrictTown;
import lk.agritech.connect.weather.internal.domain.ForecastState;
import lk.agritech.connect.weather.internal.repository.ForecastQueries;
import lk.agritech.connect.weather.internal.web.dto.DistrictForecastStatusResponse;

import org.springframework.stereotype.Service;

/**
 * How new the saved forecasts are, for administrators (ATC-094). It only reads what is
 * saved and never asks Open-Meteo.
 */
@Service
public class WeatherStatusService {

	private final ForecastQueries forecasts;

	private final AlertCheckService alertChecks;

	private final Clock clock = Clock.systemUTC();

	WeatherStatusService(ForecastQueries forecasts, AlertCheckService alertChecks) {
		this.forecasts = forecasts;
		this.alertChecks = alertChecks;
	}

	/** Every district, by ID. */
	public List<DistrictForecastStatusResponse> list() {
		Map<String, Instant> lastFetches = this.forecasts.findLastFetches();
		Map<Short, Set<String>> inUse = this.alertChecks.squaresByDistrict();
		return Arrays.stream(DistrictTown.values())
			.map((town) -> status(town, inUse.getOrDefault((short) town.districtId(), Set.of()), lastFetches))
			.toList();
	}

	/** One place without a fresh forecast is enough to show the district as a problem. */
	private DistrictForecastStatusResponse status(DistrictTown town, Set<String> squares,
			Map<String, Instant> lastFetches) {
		if (squares.isEmpty()) {
			return new DistrictForecastStatusResponse(town.districtId(), lastFetches.get(town.point().gridKey()),
					ForecastState.NOT_IN_USE, 0);
		}
		Instant oldest = squares.stream().allMatch(lastFetches::containsKey)
				? squares.stream().map(lastFetches::get).min(Comparator.naturalOrder()).orElseThrow() : null;
		return new DistrictForecastStatusResponse(town.districtId(), oldest,
				ForecastState.of(oldest, true, this.clock.instant()), squares.size());
	}

}
