package lk.agritech.connect.admin.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lk.agritech.connect.admin.internal.domain.ReportDecision;

/**
 * The answer to a case (ATC-092).
 *
 * @param reason the reported user reads it, except when nothing is wrong
 */
public record DecideReportRequest(@NotNull ReportDecision decision, @NotBlank @Size(max = 500) String reason,
		@Schema(nullable = true, description = "Which listing the decision is about. Needed when the reports name more "
				+ "than one, and only for a decision about a listing.") Long listingId) {

}
