package lk.agritech.connect.crops.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.crops.internal.service.FarmActivityService;
import lk.agritech.connect.crops.internal.web.dto.FarmActivityResponse;
import lk.agritech.connect.crops.internal.web.dto.RecordActivityRequest;
import lk.agritech.connect.crops.internal.web.dto.RecordFertilizerRequest;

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
 * The work a farmer did for their own crop cycles (ATC-018), also the fertilizer they
 * used (ATC-019). Only farmers may call it; a cycle of someone else is a 404.
 */
@RestController
@RequestMapping("/api/crops/crop-cycles/{cycleId}")
@Tag(name = "crops")
@PreAuthorize("hasRole('FARMER')")
class FarmActivityController {

	private final FarmActivityService service;

	FarmActivityController(FarmActivityService service) {
		this.service = service;
	}

	@GetMapping("/activities")
	@Operation(summary = "The farm work done for one of my crop cycles",
			description = "The latest first. 404 when the cycle is not mine.")
	List<FarmActivityResponse> list(@PathVariable long cycleId, @AuthenticationPrincipal Jwt user) {
		return this.service.list(cycleId, userId(user));
	}

	@PostMapping("/activities")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Record farm work for one of my crop cycles",
			description = "Only WATERING can have a water amount, and it is optional. FERTILIZING has its own endpoint. 404 when the cycle is not mine; "
					+ "409 when it is finished; 400 VALIDATION_FAILED when a field breaks a rule, for example a "
					+ "date in the future.")
	FarmActivityResponse record(@PathVariable long cycleId, @Valid @RequestBody RecordActivityRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.record(cycleId, userId(user), request);
	}

	@PostMapping("/fertilizer-uses")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Record fertilizer used for one of my crop cycles",
			description = "Saved as a FERTILIZING activity; a cost is also saved as an expense. 404 when the cycle is "
					+ "not mine; 409 when it is finished; 400 VALIDATION_FAILED when a field breaks a rule, for "
					+ "example an amount of 0.")
	FarmActivityResponse recordFertilizer(@PathVariable long cycleId,
			@Valid @RequestBody RecordFertilizerRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.recordFertilizer(cycleId, userId(user), request);
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
