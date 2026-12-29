package lk.agritech.connect.finance.internal.web;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.finance.internal.service.MoneySummaryService;
import lk.agritech.connect.finance.internal.web.dto.MoneySummaryResponse;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * A farmer's costs and income between two days, to read or print (ATC-030). Only farmers
 * may call it, for their own records.
 */
@RestController
@RequestMapping("/api/finance/summary")
@Tag(name = "finance")
@PreAuthorize("hasRole('FARMER')")
class MoneySummaryController {

	private final MoneySummaryService service;

	MoneySummaryController(MoneySummaryService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "My costs and income between two days",
			description = "The costs by kind, the income by source, the estimated result and a row for each crop. "
					+ "At most 5 years. 404 when the crop cycle is not mine.")
	MoneySummaryResponse find(
			@Parameter(description = "The first day, for example 2026-10-01.") @RequestParam @DateTimeFormat(
					iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@Parameter(description = "The last day, for example 2026-12-31.") @RequestParam @DateTimeFormat(
					iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@Parameter(
					description = "Only this crop. Without it, income that belongs to no crop is included.") @RequestParam(
							required = false) @Positive Long cropCycleId,
			@AuthenticationPrincipal Jwt user) {
		return this.service.find(userId(user), from, to, cropCycleId);
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
