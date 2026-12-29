package lk.agritech.connect.weather.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.weather.internal.service.ForecastService;
import lk.agritech.connect.weather.internal.web.dto.ForecastResponse;
import lk.agritech.connect.weather.internal.web.dto.MapPointRequest;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Weather forecast by district (ATC-032), by plot and for a point on the map (ATC-031).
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

	@GetMapping("/plots/{plotId}")
	@PreAuthorize("hasRole('FARMER')")
	@Operation(summary = "Weather forecast for one of my plots",
			description = "For the place of the plot. Without one, for another plot on the same farm, or for the main "
					+ "town of the district: place says which. 404 when the plot is not mine.")
	ForecastResponse forPlot(@PathVariable long plotId, @AuthenticationPrincipal Jwt farmer) {
		return this.service.forPlot(plotId, userId(farmer));
	}

	/** POST, so that the place is not in the address, which logs and browsers keep. */
	@PostMapping("/map-point")
	@PreAuthorize("hasAnyRole('FARMER', 'ADMIN')")
	@Operation(summary = "Weather forecast for a point on the map",
			description = "The point is not saved for the user. 429 after 30 points in one hour.")
	ForecastResponse forMapPoint(@Valid @RequestBody MapPointRequest point, @AuthenticationPrincipal Jwt user) {
		return this.service.forMapPoint(point.latitude(), point.longitude(), userId(user));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt token) {
		return Long.parseLong(token.getSubject());
	}

}
