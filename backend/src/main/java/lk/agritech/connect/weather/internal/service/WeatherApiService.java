package lk.agritech.connect.weather.internal.service;

import java.time.LocalDate;
import java.time.ZoneId;

import lk.agritech.connect.weather.WeatherApi;
import lk.agritech.connect.weather.internal.repository.AlertQueries;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The answers the weather module gives other modules ({@link WeatherApi}). */
@Service
class WeatherApiService implements WeatherApi {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private final AlertQueries alerts;

	WeatherApiService(AlertQueries alerts) {
		this.alerts = alerts;
	}

	@Override
	@Transactional(readOnly = true)
	public long countOpenAlerts() {
		return this.alerts.countOpen(LocalDate.now(SRI_LANKA));
	}

}
