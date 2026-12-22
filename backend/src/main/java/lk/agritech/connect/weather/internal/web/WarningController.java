package lk.agritech.connect.weather.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.weather.internal.service.WarningService;
import lk.agritech.connect.weather.internal.web.dto.WeatherWarningResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Official severe-weather warnings for farmers (ATC-035).
 */
@RestController
@RequestMapping("/api/weather/warnings")
@Tag(name = "weather")
class WarningController {

	private final WarningService service;

	WarningController(WarningService service) {
		this.service = service;
	}

	@GetMapping
	@PreAuthorize("hasAnyRole('FARMER', 'ADMIN')")
	@Operation(summary = "Official warnings that cover a district now",
			description = "Most severe first, then newest. An empty list means no warning was entered. It does not "
					+ "mean the weather is safe.")
	List<WeatherWarningResponse> warnings(
			@Parameter(description = "The district, 1 to 25.", required = true) @RequestParam(
					required = false) @NotNull(message = "Choose a district.") @Positive(
							message = "Choose a district from the list.") Integer districtId) {
		return this.service.activeIn(districtId);
	}

}
