package lk.agritech.connect.accounts.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.accounts.internal.service.ApplicationService;
import lk.agritech.connect.accounts.internal.web.dto.ApplicationResponse;
import lk.agritech.connect.accounts.internal.web.dto.SaveDealerApplicationRequest;
import lk.agritech.connect.accounts.internal.web.dto.SaveOfficerApplicationRequest;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The user's own application to work as a dealer or officer (ATC-008). Open to every
 * signed-in user, because someone who waits for approval has no role yet.
 */
@RestController
@RequestMapping("/api/accounts/application")
@PreAuthorize("isAuthenticated()")
@Tag(name = "accounts")
class ApplicationController {

	private final ApplicationService service;

	ApplicationController(ApplicationService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "My application as a dealer or officer",
			description = "With the decision and its reason. 404 for everyone else.")
	ApplicationResponse get(@AuthenticationPrincipal Jwt user) {
		return this.service.get(userId(user));
	}

	@PutMapping("/dealer")
	@Operation(summary = "Correct my dealer details and ask for approval",
			description = "Replaces an open request, or makes a new one after a refusal. 409 CONFLICT when approved.")
	ApplicationResponse saveDealer(@Valid @RequestBody SaveDealerApplicationRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.saveDealer(userId(user), request);
	}

	@PutMapping("/officer")
	@Operation(summary = "Correct my officer details and ask for approval",
			description = "Replaces an open request, or makes a new one after a refusal. 409 CONFLICT when approved.")
	ApplicationResponse saveOfficer(@Valid @RequestBody SaveOfficerApplicationRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.saveOfficer(userId(user), request);
	}

	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
