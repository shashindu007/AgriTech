package lk.agritech.connect.admin.internal.web.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.admin.internal.domain.ModerationAction;
import lk.agritech.connect.admin.internal.domain.ReportTarget;

/**
 * A decision of an administrator (ATC-092).
 */
public record ModerationActionResponse(long id, ModerationAction action, ReportTarget targetType, String adminName,
		String reason, Instant createdAt, long reportCount, @Schema(nullable = true) String userName,
		@Schema(nullable = true) ReportedListingResponse listing,
		@Schema(description = "This listing is hidden now.") boolean canShowAgain) {

}
