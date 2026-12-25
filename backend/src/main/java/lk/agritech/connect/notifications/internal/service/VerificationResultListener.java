package lk.agritech.connect.notifications.internal.service;

import java.util.HashMap;
import java.util.Map;

import lk.agritech.connect.accounts.events.VerificationDecided;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Tells a user the result of a verification request, with the reason (ATC-008). It runs
 * after the decision is saved; Spring Modulith keeps the event until this has worked.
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
		// A buyer sees the verification on the profile page (ATC-007)
		String link = "BUYER".equals(event.role()) ? "/profile" : "/application";
		this.notifications.send(new NewNotification(event.userId(), NotificationType.VERIFICATION_RESULT, params, link,
				"verification:" + event.requestId()));
	}

}
