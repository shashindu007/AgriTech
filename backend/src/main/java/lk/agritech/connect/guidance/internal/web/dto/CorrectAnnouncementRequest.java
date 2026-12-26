package lk.agritech.connect.guidance.internal.web.dto;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.guidance.internal.domain.AnnouncementContent;
import lk.agritech.connect.guidance.internal.domain.AudienceRole;

/** The corrected version of an announcement, with the reason (ATC-095). */
@Schema(description = "The whole announcement as it should be, and why it is corrected.")
public record CorrectAnnouncementRequest(
		@NotBlank(message = "Enter the English title.") @Size(max = AnnouncementLimits.TITLE_MAX,
				message = AnnouncementLimits.TITLE_TOO_LONG) @Pattern(regexp = AnnouncementLimits.NO_NUL,
						message = AnnouncementLimits.BAD_TEXT) String titleEn,
		@NotBlank(message = "Enter the Sinhala title.") @Size(max = AnnouncementLimits.TITLE_MAX,
				message = AnnouncementLimits.TITLE_TOO_LONG) @Pattern(regexp = AnnouncementLimits.NO_NUL,
						message = AnnouncementLimits.BAD_TEXT) String titleSi,
		@NotBlank(message = "Enter the English text.") @Size(max = AnnouncementLimits.TEXT_MAX,
				message = AnnouncementLimits.TEXT_TOO_LONG) @Pattern(regexp = AnnouncementLimits.NO_NUL,
						message = AnnouncementLimits.BAD_TEXT) String textEn,
		@NotBlank(message = "Enter the Sinhala text.") @Size(max = AnnouncementLimits.TEXT_MAX,
				message = AnnouncementLimits.TEXT_TOO_LONG) @Pattern(regexp = AnnouncementLimits.NO_NUL,
						message = AnnouncementLimits.BAD_TEXT) String textSi,
		@Schema(nullable = true, description = "Empty: every role.") AudienceRole role,
		@Schema(description = "Empty: every district. With a role, both must match.") @NotNull(
				message = AnnouncementLimits.CHOOSE_DISTRICT) @Size(max = AnnouncementLimits.DISTRICTS_MAX,
						message = "Choose 25 districts or fewer.") List<@NotNull(
								message = AnnouncementLimits.CHOOSE_DISTRICT) Integer> districtIds,
		@Schema(description = "Today or later, in Sri Lanka.") @NotNull(
				message = "Enter the first day.") LocalDate startsOn,
		@Schema(description = "Shown until the end of this day. At most one year after the first day.") @NotNull(
				message = "Enter the last day.") LocalDate endsOn,
		@Schema(description = "The version of the announcement that was opened.") @NotNull(
				message = "Send the version of the announcement.") Integer version,
		@Schema(description = "Why it is corrected. Kept in the audit history.") @NotBlank(
				message = "Enter a reason.") @Size(max = AnnouncementLimits.REASON_MAX,
						message = AnnouncementLimits.REASON_TOO_LONG) String reason) {

	/** The announcement to save, with its text trimmed. */
	public AnnouncementContent content() {
		return new AnnouncementContent(this.titleEn, this.titleSi, this.textEn, this.textSi, this.role,
				this.districtIds, this.startsOn, this.endsOn);
	}

}
