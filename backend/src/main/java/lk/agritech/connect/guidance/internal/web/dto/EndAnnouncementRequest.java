package lk.agritech.connect.guidance.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Why an announcement is ended early (ATC-095). */
@Schema(description = "Why the announcement is ended now. Kept in the audit history.")
public record EndAnnouncementRequest(@NotBlank(message = "Enter a reason.") @Size(max = AnnouncementLimits.REASON_MAX,
		message = AnnouncementLimits.REASON_TOO_LONG) String reason) {

}
