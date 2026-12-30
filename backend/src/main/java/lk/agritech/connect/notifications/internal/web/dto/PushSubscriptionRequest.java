package lk.agritech.connect.notifications.internal.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * What {@code PushSubscription.toJSON()} of a browser gives (ATC-088), so the website can
 * send it as it is.
 */
public record PushSubscriptionRequest(@NotBlank @Size(max = 2000) String endpoint, @NotNull @Valid Keys keys) {

	public record Keys(@NotBlank @Size(max = 100) String p256dh, @NotBlank @Size(max = 50) String auth) {

	}

	/** The endpoint is a secret of the browser, so it never gets into a log. */
	@Override
	public String toString() {
		return "PushSubscriptionRequest[****]";
	}

}
