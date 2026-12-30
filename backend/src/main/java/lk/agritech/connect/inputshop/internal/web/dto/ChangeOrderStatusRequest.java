package lk.agritech.connect.inputshop.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatus;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatusChange;

/** The next step of a received order (ATC-083). */
public record ChangeOrderStatusRequest(@Schema(
		description = "The status I see now. When it is not the status any more, nothing changes (409).") @NotNull(
				message = "Send the status you see.") InputOrderStatus seenStatus,
		@NotNull(message = "Choose the new status.") InputOrderStatus status,
		@Schema(nullable = true, description = "Needed for CANCELLED. The farmer reads it.") @Size(max = 500,
				message = "Keep the reason to 500 characters or fewer.") String reason) {

	public InputOrderStatusChange toChange() {
		return new InputOrderStatusChange(this.seenStatus, this.status, this.reason);
	}

}
