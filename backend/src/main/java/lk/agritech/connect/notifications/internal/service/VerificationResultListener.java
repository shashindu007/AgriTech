package lk.agritech.connect.notifications.internal.service;

import java.util.HashMap;
import java.util.Map;

import lk.agritech.connect.accounts.events.VerificationDecided;
import lk.agritech.connect.accounts.events.VerificationRemoved;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Tells a user the result of a verification request (ATC-008) and when a verification is
 * taken back (ATC-091), with the reason. It runs after the decision is saved; Spring
 * Modulith keeps the event until this has worked.
 */
@Component
class VerificationResultListener {

	private final NotificationsApi notifications;

	VerificationResultListener(NotificationsApi notifications) {
		this.notifications = notifications;
	}

	@ApplicationModuleListener
	void on(VerificationDecided event) {
		Map<String, String> params = new HashMap<>();
		params.put("role", event.role());
		params.put("result", event.approved() ? "APPROVED" : "REJECTED");
		if (event.reason() != null) {
			params.put("reason", event.reason());
		}
		this.notifications.send(new NewNotification(event.userId(), NotificationType.VERIFICATION_RESULT, params,
				linkFor(event.role()), "verification:" + event.requestId()));
	}

	@ApplicationModuleListener
	void on(VerificationRemoved event) {
		Map<String, String> params = Map.of("role", event.role(), "result", "REMOVED", "reason", event.reason());
		this.notifications.send(new NewNotification(event.userId(), NotificationType.VERIFICATION_RESULT, params,
				linkFor(event.role()), "verification-removed:" + event.requestId()));
	}

	/** Farmers and buyers see the verification on the profile page. */
	private static String linkFor(String role) {
		return switch (role) {
			case "FARMER", "BUYER" -> "/profile";
			default -> "/application";
		};
	}

}
