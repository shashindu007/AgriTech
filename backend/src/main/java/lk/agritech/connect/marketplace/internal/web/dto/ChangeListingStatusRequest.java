package lk.agritech.connect.marketplace.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lk.agritech.connect.marketplace.internal.domain.ListingStatus;

/**
 * Publishes, pauses or closes a listing (ATC-056).
 *
 * @param status the new status
 * @param version the version of the listing the farmer was looking at
 */
public record ChangeListingStatusRequest(
		@Schema(description = "ACTIVE to publish, PAUSED or CLOSED.") @NotNull(
				message = "Choose the new status.") ListingStatus status,
		@NotNull(message = UpdateListingRequest.VERSION_NEEDED) Integer version) {

}
