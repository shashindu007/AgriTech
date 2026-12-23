package lk.agritech.connect.weather.internal.web.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.weather.internal.domain.WarningContent;
import lk.agritech.connect.weather.internal.domain.WarningSeverity;

/**
 * The corrected version of an active warning, with the reason (ATC-035).
 */
@Schema(description = "The whole warning as it should be, and why it is corrected.")
public record CorrectWeatherWarningRequest(@NotNull(message = "Choose how serious it is.") WarningSeverity severity,
		@NotBlank(message = "Enter the English title.") @Size(max = WarningLimits.TITLE_MAX,
				message = WarningLimits.TITLE_TOO_LONG) String titleEn,
		@NotBlank(message = "Enter the Sinhala title.") @Size(max = WarningLimits.TITLE_MAX,
				message = WarningLimits.TITLE_TOO_LONG) String titleSi,
		@NotBlank(message = "Enter the English message.") @Size(max = WarningLimits.MESSAGE_MAX,
				message = WarningLimits.MESSAGE_TOO_LONG) String messageEn,
		@NotBlank(message = "Enter the Sinhala message.") @Size(max = WarningLimits.MESSAGE_MAX,
				message = WarningLimits.MESSAGE_TOO_LONG) String messageSi,
		@Schema(nullable = true) @Size(max = WarningLimits.LINK_MAX,
				message = "Keep the link to 500 characters or fewer.") @Pattern(regexp = WarningLimits.WEB_LINK,
						message = "Enter a link that starts with http:// or https://.") String sourceUrl,
		@Schema(description = "When the department issued it. Not in the future.") @NotNull(
				message = "Enter when it was issued.") Instant issuedAt,
		@Schema(description = "When it ends. After the issue time and in the future.") @NotNull(
				message = "Enter when it ends.") Instant validUntil,
		@NotEmpty(message = "Choose at least one district.") @Size(max = WarningLimits.DISTRICTS_MAX,
				message = "Choose 25 districts or fewer.") List<@NotNull(
						message = WarningLimits.CHOOSE_DISTRICT) Integer> districtIds,
		@Schema(description = "The version of the warning that was opened.") @NotNull(
				message = "Send the version of the warning.") Integer version,
		@Schema(description = "Why it is corrected. Kept in the audit history.") @NotBlank(
				message = "Enter a reason.") @Size(max = WarningLimits.REASON_MAX,
						message = "Keep the reason to 500 characters or fewer.") String reason) {

	/** The warning to save, with its text trimmed. */
	public WarningContent content() {
		return new WarningContent(this.severity, this.titleEn, this.titleSi, this.messageEn, this.messageSi,
				this.sourceUrl, this.issuedAt, this.validUntil, this.districtIds);
	}

	/** The reason, trimmed. */
	public String cleanReason() {
		return WarningContent.clean(this.reason);
	}

}
