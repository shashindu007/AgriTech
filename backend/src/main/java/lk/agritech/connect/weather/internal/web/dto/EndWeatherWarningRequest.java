package lk.agritech.connect.weather.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.weather.internal.domain.WarningContent;

/**
 * Why a warning is ended early (ATC-035), for example because the department cancelled
 * it.
 */
@Schema(description = "Why the warning is ended now. Kept in the audit history.")
public record EndWeatherWarningRequest(@NotBlank(message = "Enter a reason.") @Size(max = WarningLimits.REASON_MAX,
		message = "Keep the reason to 500 characters or fewer.") String reason) {

	/** The reason, trimmed. */
	public String cleanReason() {
		return WarningContent.clean(this.reason);
	}

}
