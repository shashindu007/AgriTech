package lk.agritech.connect.accounts.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.accounts.internal.service.PrivacyService;
import lk.agritech.connect.accounts.internal.web.dto.PrivacyRequest;
import lk.agritech.connect.accounts.internal.web.dto.PrivacyResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own privacy choices (ATC-006). Nobody else can read them here. */
@RestController
@RequestMapping("/api/accounts/me/privacy")
@PreAuthorize("isAuthenticated()")
@Tag(name = "accounts")
class PrivacyController {

	private final PrivacyService service;

	PrivacyController(PrivacyService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "What I share",
			description = "Everything is false until the user chooses it. The preview is what the people I trade "
					+ "with see now.")
	PrivacyResponse get(@AuthenticationPrincipal Jwt user) {
		return this.service.get(userId(user));
	}

	@PutMapping
	@Operation(summary = "Choose what I share", description = "All four choices are needed.")
	PrivacyResponse save(@Valid @RequestBody PrivacyRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.save(userId(user), request);
	}

	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
