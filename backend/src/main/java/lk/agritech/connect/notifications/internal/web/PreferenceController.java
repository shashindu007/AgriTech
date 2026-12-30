package lk.agritech.connect.notifications.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.notifications.internal.service.PreferenceService;
import lk.agritech.connect.notifications.internal.web.dto.PreferencesResponse;
import lk.agritech.connect.notifications.internal.web.dto.SavePreferencesRequest;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Which notifications the signed-in user wants (ATC-086), for every role. */
@RestController
@RequestMapping("/api/notifications/preferences")
@PreAuthorize("isAuthenticated()")
@Tag(name = "notifications")
class PreferenceController {

	private final PreferenceService service;

	PreferenceController(PreferenceService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "Which notifications I want",
			description = "In the app everything is on until the user switches it off. Email is off until the user "
					+ "switches it on. Push is on, and goes to the browsers that the user turned on.")
	PreferencesResponse get(@AuthenticationPrincipal Jwt user) {
		return this.service.get(userId(user));
	}

	@PutMapping
	@Operation(summary = "Choose which notifications I want",
			description = "Only the types in the list change. News about the user's own account cannot be switched off.")
	PreferencesResponse save(@Valid @RequestBody SavePreferencesRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.save(userId(user), request);
	}

	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
