package lk.agritech.connect.notifications.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.notifications.internal.service.PushSubscriptionService;
import lk.agritech.connect.notifications.internal.web.dto.DeletePushSubscriptionRequest;
import lk.agritech.connect.notifications.internal.web.dto.PushKeyResponse;
import lk.agritech.connect.notifications.internal.web.dto.PushSubscriptionRequest;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The browsers of the signed-in user that get push messages (ATC-088), for every role.
 */
@RestController
@RequestMapping("/api/notifications")
@PreAuthorize("isAuthenticated()")
@Tag(name = "notifications")
class PushSubscriptionController {

	private final PushSubscriptionService service;

	PushSubscriptionController(PushSubscriptionService service) {
		this.service = service;
	}

	@GetMapping("/push-key")
	@Operation(summary = "The public key a browser needs to subscribe",
			description = "The key is null when this server has no push: then do not offer it.")
	PushKeyResponse key() {
		return this.service.key();
	}

	@PostMapping("/push-subscriptions")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Send push messages to this browser",
			description = "Send PushSubscription.toJSON() of the browser. Again is fine. At most 10 for each user: the "
					+ "oldest is forgotten. Only the push services of Google, Mozilla, Apple and Microsoft are allowed. "
					+ "409 when this server has no push.")
	void save(@Valid @RequestBody PushSubscriptionRequest request, @AuthenticationPrincipal Jwt user) {
		this.service.save(Long.parseLong(user.getSubject()), request);
	}

	@DeleteMapping("/push-subscriptions")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Send nothing more to this browser",
			description = "Also 204 when it was not known. The browser of somebody else stays as it is.")
	void delete(@Valid @RequestBody DeletePushSubscriptionRequest request, @AuthenticationPrincipal Jwt user) {
		this.service.delete(Long.parseLong(user.getSubject()), request.endpoint());
	}

}
