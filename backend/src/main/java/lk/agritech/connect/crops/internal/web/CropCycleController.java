package lk.agritech.connect.crops.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.crops.internal.service.CropCycleService;
import lk.agritech.connect.crops.internal.web.dto.ChangeStageRequest;
import lk.agritech.connect.crops.internal.web.dto.CreateCropCycleRequest;
import lk.agritech.connect.crops.internal.web.dto.CropCycleResponse;
import lk.agritech.connect.crops.internal.web.dto.PreviousCropResponse;
import lk.agritech.connect.crops.internal.web.dto.StageChangeResponse;
import lk.agritech.connect.crops.internal.web.dto.UpdateCropCycleRequest;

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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The crop cycles on a farmer's own plots (ATC-016). Only farmers may call it; a cycle or
 * plot of someone else is a 404.
 */
@RestController
@RequestMapping("/api/crops/crop-cycles")
@Tag(name = "crops")
@PreAuthorize("hasRole('FARMER')")
class CropCycleController {

	private final CropCycleService service;

	CropCycleController(CropCycleService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "List my crop cycles",
			description = "On all my plots in use. Active cycles first, then the latest planting date.")
	List<CropCycleResponse> list(@AuthenticationPrincipal Jwt user) {
		return this.service.list(userId(user));
	}

	@GetMapping("/history")
	@Operation(summary = "List my previous crops",
			description = "Completed and abandoned cycles, and every cycle on a plot I removed. The latest planting "
					+ "date first. Read their stages, work, costs and harvests with the cycle ID.")
	List<PreviousCropResponse> history(@AuthenticationPrincipal Jwt user) {
		return this.service.history(userId(user));
	}

	@GetMapping("/{id}")
	@Operation(summary = "One of my crop cycles",
			description = "Also one on a plot I removed. 404 when there is no such cycle or it is not mine.")
	CropCycleResponse get(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.getForReading(id, userId(user));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Plan a crop on one of my plots",
			description = "Starts in the LAND_PREP stage. One plot can have many cycles. 404 when the plot is not "
					+ "mine; 400 VALIDATION_FAILED when a field breaks a rule, for example a harvest date before the "
					+ "planting date.")
	CropCycleResponse create(@Valid @RequestBody CreateCropCycleRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.create(userId(user), request);
	}

	@PutMapping("/{id}")
	@Operation(summary = "Change the plan of one of my crop cycles",
			description = "The plot and crop stay the same. 404 when the cycle is not mine; 409 when it is completed "
					+ "or abandoned.")
	CropCycleResponse update(@PathVariable long id, @Valid @RequestBody UpdateCropCycleRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.update(id, userId(user), request);
	}

	@GetMapping("/{id}/stage-changes")
	@Operation(summary = "The stages of one of my crop cycles",
			description = "Each stage with the time it started, the oldest first. 404 when the cycle is not mine.")
	List<StageChangeResponse> stageChanges(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.stageChanges(id, userId(user));
	}

	@PostMapping("/{id}/stage")
	@Operation(summary = "Move one of my crop cycles to another stage",
			description = "Saves the date of the change. COMPLETED finishes the cycle. 404 when the cycle is not "
					+ "mine; 409 when it is finished or already in this stage.")
	CropCycleResponse changeStage(@PathVariable long id, @Valid @RequestBody ChangeStageRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.changeStage(id, userId(user), request.stage());
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
