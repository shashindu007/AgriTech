package lk.agritech.connect.crops.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.crops.internal.service.HarvestService;
import lk.agritech.connect.crops.internal.web.dto.HarvestResponse;
import lk.agritech.connect.crops.internal.web.dto.RecordHarvestRequest;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The actual harvests of a farmer's own crop cycles (ATC-022). Only farmers may call it;
 * a cycle of someone else is a 404.
 */
@RestController
@RequestMapping("/api/crops/crop-cycles/{cycleId}/harvests")
@Tag(name = "crops")
@PreAuthorize("hasRole('FARMER')")
class HarvestController {

	private final HarvestService service;

	HarvestController(HarvestService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "The actual harvests of one of my crop cycles",
			description = "The latest first. 404 when the cycle is not mine.")
	List<HarvestResponse> list(@PathVariable long cycleId, @AuthenticationPrincipal Jwt user) {
		return this.service.list(cycleId, userId(user));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Record an actual harvest of one of my crop cycles",
			description = "404 when the cycle is not mine; 409 when it is finished; 400 VALIDATION_FAILED when a field "
					+ "breaks a rule, for example a loss above the quantity.")
	HarvestResponse record(@PathVariable long cycleId, @Valid @RequestBody RecordHarvestRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.record(cycleId, userId(user), request);
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
