package lk.agritech.connect.admin.internal.web.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.admin.internal.domain.ReportTarget;

/**
 * All open reports about one listing or user (ATC-092).
 *
 * @param reportId the newest report; the decision is sent for this one
 * @param reports the newest ones, at most 20
 * @param listing the listing, or where the seller was reported
 */
public record ReportCaseResponse(long reportId, ReportTarget targetType, Instant firstReportedAt, long reportCount,
		List<ReportEntryResponse> reports, @Schema(nullable = true) ReportedUserResponse user,
		@Schema(nullable = true) ReportedListingResponse listing,
		@Schema(description = "It is about me. Another administrator has to decide it.") boolean own,
		boolean canHideListing, boolean canRemoveListing, boolean canSuspend) {

}
