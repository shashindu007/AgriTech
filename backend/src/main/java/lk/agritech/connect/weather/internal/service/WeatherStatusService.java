package lk.agritech.connect.weather.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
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
		Set<Short> inUse = this.alertChecks.districtsInUse();
		Instant now = this.clock.instant();
		return Arrays.stream(DistrictTown.values()).map((town) -> {
			Instant fetchedAt = lastFetches.get(town.point().gridKey());
			boolean used = inUse.contains((short) town.districtId());
			return new DistrictForecastStatusResponse(town.districtId(), fetchedAt,
					ForecastState.of(fetchedAt, used, now));
		}).toList();
	}

}
