package lk.agritech.connect.farms.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.farms.internal.service.FarmService;
import lk.agritech.connect.farms.internal.web.dto.FarmFormOptionsResponse;
import lk.agritech.connect.farms.internal.web.dto.FarmResponse;
import lk.agritech.connect.farms.internal.web.dto.SaveFarmRequest;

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
 * A farmer's own farms (ATC-010). Only farmers may call it, and each farmer sees only
 * their own farms: someone else's farm is a 404.
 */
@RestController
@RequestMapping("/api/farms")
@Tag(name = "farms")
@PreAuthorize("hasRole('FARMER')")
class FarmController {

	private final FarmService service;

	FarmController(FarmService service) {
		this.service = service;
	}

	@GetMapping("/farms")
	@Operation(summary = "List my farms", description = "By name, each with the number of plots in use.")
	List<FarmResponse> list(@AuthenticationPrincipal Jwt user) {
		return this.service.list(userId(user));
	}

	@GetMapping("/farms/{id}")
	@Operation(summary = "One of my farms", description = "404 when there is no such farm or it is not mine.")
	FarmResponse get(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.get(id, userId(user));
	}

	@PostMapping("/farms")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add a farm",
			description = "400 VALIDATION_FAILED when a field breaks a rule; 409 when I already have a farm "
					+ "with this name (any upper or lower case).")
	FarmResponse create(@Valid @RequestBody SaveFarmRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.create(userId(user), request);
	}

	@PutMapping("/farms/{id}")
	@Operation(summary = "Change one of my farms",
			description = "404 when the farm is not mine; 409 when another of my farms has the new name.")
	FarmResponse update(@PathVariable long id, @Valid @RequestBody SaveFarmRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.update(id, userId(user), request);
	}

	@GetMapping("/form-options")
	@Operation(summary = "Districts and land area units for the farm and plot forms")
	FarmFormOptionsResponse formOptions() {
		return this.service.formOptions();
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
