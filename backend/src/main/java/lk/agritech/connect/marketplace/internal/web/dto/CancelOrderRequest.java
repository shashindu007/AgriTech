package lk.agritech.connect.marketplace.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Why the farmer or the buyer cancels an order (ATC-074). */
public record CancelOrderRequest(@Schema(description = "The other side sees it in the history of the order.") @NotBlank(
		message = "Enter a reason.") @Size(max = 500,
				message = "Keep the reason to 500 characters or fewer.") String reason) {

	public CancelOrderRequest {
		reason = (reason != null) ? reason.strip() : null;
	}

}
