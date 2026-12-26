package lk.agritech.connect.accounts.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.accounts.internal.service.BuyerProfileService;
import lk.agritech.connect.accounts.internal.web.dto.BuyerProfileResponse;
import lk.agritech.connect.accounts.internal.web.dto.SaveBuyerProfileRequest;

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

/** A buyer's own profile (ATC-007). Nobody else can read it here. */
@RestController
@RequestMapping("/api/accounts/buyer-profile")
@PreAuthorize("hasRole('BUYER')")
@Tag(name = "accounts")
class BuyerProfileController {

	private final BuyerProfileService service;

	BuyerProfileController(BuyerProfileService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "My buyer profile", description = "404 when nothing is saved yet.")
	BuyerProfileResponse get(@AuthenticationPrincipal Jwt user) {
		return this.service.get(userId(user));
	}

	@PutMapping
	@Operation(summary = "Save my buyer profile",
			description = "A verified buyer who changes the name, business name or phone number has to ask for "
					+ "verification again. 409 CONFLICT for a new name when an administrator approved the old one "
					+ "for a dealer or officer.")
	BuyerProfileResponse save(@Valid @RequestBody SaveBuyerProfileRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.save(userId(user), request);
	}

	@PostMapping("/verification-request")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Ask to be verified as a buyer",
			description = "An administrator decides. 400 VALIDATION_FAILED without a saved phone number; 409 CONFLICT "
					+ "when a request is open or approved already.")
	BuyerProfileResponse requestVerification(@AuthenticationPrincipal Jwt user) {
		return this.service.requestVerification(userId(user));
	}

	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
