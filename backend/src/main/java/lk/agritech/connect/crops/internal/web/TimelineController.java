package lk.agritech.connect.crops.internal.web;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.crops.internal.service.TimelineService;
import lk.agritech.connect.crops.internal.web.dto.TimelineResponse;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * A farmer's farm calendar (ATC-024). Only farmers may call it, and it shows only their
 * own crops and reminders.
 */
@RestController
@RequestMapping("/api/crops/timeline")
@Tag(name = "crops")
@PreAuthorize("hasRole('FARMER')")
class TimelineController {

	private final TimelineService service;

	TimelineController(TimelineService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "My farm calendar",
			description = "Planting and harvest dates, stages, work, harvests, costs and reminders of my crops, in "
					+ "date order. At most 100 days. 404 when the crop is not mine.")
	TimelineResponse find(
			@Parameter(description = "The first day, for example 2026-12-01.") @RequestParam @DateTimeFormat(
					iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@Parameter(description = "The last day, for example 2026-12-31.") @RequestParam @DateTimeFormat(
					iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@Parameter(description = "Only this crop. While it grows, the reminders for its whole plot are "
					+ "included.") @RequestParam(required = false) @Positive Long cropCycleId,
			@AuthenticationPrincipal Jwt user) {
		return this.service.find(userId(user), from, to, cropCycleId);
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
