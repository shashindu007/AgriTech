package lk.agritech.connect.weather.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lk.agritech.connect.weather.internal.service.WeatherStatusService;
import lk.agritech.connect.weather.internal.web.dto.DistrictForecastStatusResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Shows administrators whether the forecasts are refreshed (ATC-094). */
@RestController
@RequestMapping("/api/admin/weather/status")
@Tag(name = "weather")
@PreAuthorize("hasRole('ADMIN')")
class AdminWeatherStatusController {

	private final WeatherStatusService service;

	AdminWeatherStatusController(WeatherStatusService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "The last forecast update of every district",
			description = "LATE: crops grow there, and the forecast is older than 6 hours. It asks Open-Meteo nothing.")
	List<DistrictForecastStatusResponse> status() {
		return this.service.list();
	}

}
