package lk.agritech.connect.notifications.internal.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The browser to forget (ATC-088). In the body and not in the address, because the
 * endpoint is a secret and addresses are in access logs.
 */
public record DeletePushSubscriptionRequest(@NotBlank @Size(max = 2000) String endpoint) {

	@Override
	public String toString() {
		return "DeletePushSubscriptionRequest[****]";
	}

}
