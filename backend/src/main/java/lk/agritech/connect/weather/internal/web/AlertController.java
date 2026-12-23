package lk.agritech.connect.weather.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.weather.internal.service.AlertService;
import lk.agritech.connect.weather.internal.web.dto.DismissWeatherAlertsRequest;
import lk.agritech.connect.weather.internal.web.dto.WeatherAlertResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Weather risks for the signed-in farmer's own crops (ATC-034).
 */
@RestController
@RequestMapping("/api/weather/alerts")
@Tag(name = "weather")
@PreAuthorize("hasRole('FARMER')")
class AlertController {

	private final AlertService service;

	AlertController(AlertService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "Possible weather risks for my active crops",
			description = "Today and the next two days, checked every hour. An empty list does not mean that the "
					+ "weather is safe.")
	List<WeatherAlertResponse> list(@AuthenticationPrincipal Jwt farmer) {
		return this.service.list(userId(farmer));
	}

	@PostMapping("/dismiss")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Hide alerts I have seen",
			description = "404 when one of them is not mine: then none is hidden.")
	void dismiss(@Valid @RequestBody DismissWeatherAlertsRequest request, @AuthenticationPrincipal Jwt farmer) {
		this.service.dismiss(request.alertIds(), userId(farmer));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt token) {
		return Long.parseLong(token.getSubject());
	}

}
