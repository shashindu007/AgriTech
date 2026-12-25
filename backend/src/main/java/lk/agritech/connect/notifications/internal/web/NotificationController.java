package lk.agritech.connect.notifications.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.notifications.internal.service.NotificationService;
import lk.agritech.connect.notifications.internal.web.dto.NotificationListResponse;
import lk.agritech.connect.notifications.internal.web.dto.UnreadCountResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own notifications (ATC-085), for every role. */
@RestController
@RequestMapping("/api/notifications/notifications")
@PreAuthorize("isAuthenticated()")
@Tag(name = "notifications")
class NotificationController {

	private final NotificationService service;

	NotificationController(NotificationService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "My notifications", description = "The newest first.")
	NotificationListResponse list(@RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, @AuthenticationPrincipal Jwt user) {
		return this.service.list(userId(user), page, size);
	}

	@GetMapping("/unread-count")
	@Operation(summary = "How many of my notifications are unread")
	UnreadCountResponse unreadCount(@AuthenticationPrincipal Jwt user) {
		return this.service.unreadCount(userId(user));
	}

	@PostMapping("/{id}/read")
	@Operation(summary = "Mark one notification as read", description = "Answers with the new unread count.")
	UnreadCountResponse markRead(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.markRead(id, userId(user));
	}

	@PostMapping("/read-all")
	@Operation(summary = "Mark my notifications as read",
			description = "All up to the newest one the user saw (upToId), so a newer one stays unread.")
	UnreadCountResponse markAllRead(@RequestParam long upToId, @AuthenticationPrincipal Jwt user) {
		return this.service.markAllRead(userId(user), upToId);
	}

	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
