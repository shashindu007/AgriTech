package lk.agritech.connect.accounts.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.accounts.internal.service.FarmerProfileService;
import lk.agritech.connect.accounts.internal.web.dto.FarmerProfileResponse;
import lk.agritech.connect.accounts.internal.web.dto.SaveFarmerProfileRequest;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** A farmer's own profile (ATC-004). Nobody else can read it here. */
@RestController
@RequestMapping("/api/accounts/farmer-profile")
@PreAuthorize("hasRole('FARMER')")
@Tag(name = "accounts")
class FarmerProfileController {

	private final FarmerProfileService service;

	FarmerProfileController(FarmerProfileService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "My farmer profile", description = "404 when nothing is saved yet.")
	FarmerProfileResponse get(@AuthenticationPrincipal Jwt user) {
		return this.service.get(userId(user));
	}

	@PutMapping
	@Operation(summary = "Save my farmer profile",
			description = "Changes the name of the account too. A verified farmer who changes the name or the phone "
					+ "number has to ask for verification again. 400 VALIDATION_FAILED for a district that is not "
					+ "offered or a year in the future; 409 CONFLICT for a new name when an administrator approved "
					+ "the old one for a dealer or officer.")
	FarmerProfileResponse save(@Valid @RequestBody SaveFarmerProfileRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.save(userId(user), request);
	}

	@PostMapping("/verification-request")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Ask to be verified as a farmer",
			description = "An administrator decides. 400 VALIDATION_FAILED without a saved phone number; 409 CONFLICT "
					+ "when a request is open or approved already.")
	FarmerProfileResponse requestVerification(@AuthenticationPrincipal Jwt user) {
		return this.service.requestVerification(userId(user));
	}

	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
