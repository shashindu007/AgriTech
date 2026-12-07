package lk.agritech.connect.guidance.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.guidance.internal.domain.ArticleContent;

/**
 * Why a reviewer sends an article back to draft, or why a published article is archived
 * (ATC-042).
 */
@Schema(description = "The reason for a review step. Kept in the audit history.")
public record GuidanceReasonRequest(@NotBlank(message = "Enter a reason.") @Size(max = GuidanceLimits.REASON_MAX,
		message = "Keep the reason to 500 characters or fewer.") String reason) {

	/** The reason, trimmed. */
	public String cleanReason() {
		return ArticleContent.clean(this.reason);
	}

}
