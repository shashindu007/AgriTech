package lk.agritech.connect.weather.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.weather.internal.service.ForecastService;
import lk.agritech.connect.weather.internal.web.dto.ForecastResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Weather forecast (ATC-032). By district for now; by plot comes with ATC-031.
 */
@RestController
@RequestMapping("/api/weather/forecast")
@Tag(name = "weather")
class ForecastController {

	private final ForecastService service;

	ForecastController(ForecastService service) {
		this.service = service;
	}

	@GetMapping
	@PreAuthorize("hasAnyRole('FARMER', 'ADMIN')")
	@Operation(summary = "Weather forecast for the main town of a district",
			description = "Up to 7 days, today first. When the weather service cannot be reached, the last saved "
					+ "forecast is sent with stale = true, or 503 SERVICE_UNAVAILABLE when there is none.")
	ForecastResponse forecast(@Parameter(description = "The district, 1 to 25.", required = true) @RequestParam(
			required = false) @NotNull(message = "Choose a district.") @Positive(
					message = "Choose a district from the list.") Integer districtId) {
		return this.service.forDistrict(districtId);
	}

}
