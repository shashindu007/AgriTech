package lk.agritech.connect.admin.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.admin.internal.domain.ReportReason;
import lk.agritech.connect.admin.internal.domain.ReportSubject;

/**
 * A report about a listing or its seller (ATC-062). The user does not know who the seller
 * is, so the listing is always sent and the server finds the seller.
 *
 * @param subject what is reported: the listing, or who sells it
 * @param details what happened; only needed for the reason OTHER
 */
public record CreateReportRequest(@NotNull(message = "Choose the listing.") Long listingId,
		@NotNull(message = "Choose what you want to report.") ReportSubject subject,
		@NotNull(message = "Choose the reason.") ReportReason reason,
		@Schema(nullable = true) @Size(max = 1000, message = "Keep the text to 1000 characters or fewer.") @Pattern(
				regexp = "[^\\x00]*", message = "Remove special control characters from the text.") String details) {

	public CreateReportRequest {
		details = (details != null && !details.isBlank()) ? details.strip() : null;
	}

}
