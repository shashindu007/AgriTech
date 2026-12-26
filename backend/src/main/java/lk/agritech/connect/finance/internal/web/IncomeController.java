package lk.agritech.connect.finance.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.finance.internal.service.IncomeService;
import lk.agritech.connect.finance.internal.web.dto.IncomeResponse;
import lk.agritech.connect.finance.internal.web.dto.RecordIncomeRequest;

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
 * The money a farmer received (ATC-027). Only farmers may call it, for their own income.
 */
@RestController
@RequestMapping("/api/finance/income")
@Tag(name = "finance")
@PreAuthorize("hasRole('FARMER')")
class IncomeController {

	private final IncomeService service;

	IncomeController(IncomeService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "All my income", description = "The latest first, also income that belongs to no crop.")
	List<IncomeResponse> list(@AuthenticationPrincipal Jwt user) {
		return this.service.list(userId(user));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Record money I received",
			description = "The crop is optional and may be finished. 404 when the crop cycle is not mine; 400 "
					+ "VALIDATION_FAILED when a field breaks a rule, for example an amount of 0.")
	IncomeResponse record(@Valid @RequestBody RecordIncomeRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.record(userId(user), request);
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
