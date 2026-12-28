package lk.agritech.connect.admin.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A listing with its seller and what an administrator can do with it (ATC-093).
 */
public record ModerationListingResponse(ReportedListingResponse listing,
		@Schema(nullable = true) ReportedUserResponse user,
		@Schema(description = "It is my listing. Another administrator has to decide it.") boolean own, boolean canHide,
		boolean canRemove, boolean canShowAgain) {

}
