package lk.agritech.connect.weather.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.weather.internal.service.WarningService;
import lk.agritech.connect.weather.internal.web.dto.AdminWeatherWarningListResponse;
import lk.agritech.connect.weather.internal.web.dto.AdminWeatherWarningResponse;
import lk.agritech.connect.weather.internal.web.dto.CorrectWeatherWarningRequest;
import lk.agritech.connect.weather.internal.web.dto.CreateWeatherWarningRequest;
import lk.agritech.connect.weather.internal.web.dto.EndWeatherWarningRequest;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Official warnings typed in by administrators (ATC-035), because the Department of
 * Meteorology has no interface for programs. Only administrators may use it.
 */
@RestController
@RequestMapping("/api/admin/weather/warnings")
@Tag(name = "weather")
@PreAuthorize("hasRole('ADMIN')")
class AdminWarningController {

	private final WarningService service;

	AdminWarningController(WarningService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "List all official warnings, newest first", description = "Also the ones that are over.")
	AdminWeatherWarningListResponse list(@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return this.service.list(page, size);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add an official warning", description = "Farmers in its districts see it at once.")
	AdminWeatherWarningResponse add(@Valid @RequestBody CreateWeatherWarningRequest request,
			@AuthenticationPrincipal Jwt admin) {
		return this.service.add(request.content(), userId(admin));
	}

	@PutMapping("/{id}")
	@Operation(summary = "Correct an active warning, with the reason",
			description = "409 when it is over, nothing was changed, or somebody changed it since it was opened. "
					+ "Kept in the audit history.")
	AdminWeatherWarningResponse correct(@PathVariable long id, @Valid @RequestBody CorrectWeatherWarningRequest request,
			@AuthenticationPrincipal Jwt admin) {
		return this.service.correct(id, request.content(), request.version(), request.cleanReason(), userId(admin));
	}

	@PostMapping("/{id}/end")
	@Operation(summary = "End an active warning now, with the reason",
			description = "Farmers no longer see it, but it stays in the list. 409 when it is already over.")
	AdminWeatherWarningResponse end(@PathVariable long id, @Valid @RequestBody EndWeatherWarningRequest request,
			@AuthenticationPrincipal Jwt admin) {
		return this.service.end(id, request.cleanReason(), userId(admin));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt token) {
		return Long.parseLong(token.getSubject());
	}

}
