package lk.agritech.connect.admin.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One of the listings that the reports of a case name (ATC-092, ATC-093), and what an
 * administrator can do with it.
 */
public record CaseListingResponse(ReportedListingResponse listing, boolean canHide, boolean canRemove, @Schema(
		description = "It is hidden or removed, so its reports can be closed with ALREADY_HANDLED.") boolean alreadyHandled) {

}
