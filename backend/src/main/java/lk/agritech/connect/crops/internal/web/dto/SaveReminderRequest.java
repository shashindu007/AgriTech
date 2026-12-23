package lk.agritech.connect.crops.internal.web.dto;

import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.crops.internal.domain.ReminderType;
import lk.agritech.connect.crops.internal.domain.RepeatRule;

/**
 * A new or changed reminder (ATC-036). The service checks what needs two fields or the
 * database, such as a time in the past.
 *
 * @param reminderType the kind of work
 * @param title needed for OTHER, optional for the rest
 * @param cropCycleId the crop, when the work is for one crop
 * @param plotId the plot, when the work is not for one crop. Only OTHER can have neither
 * @param dueAt when the work is planned
 * @param repeatEveryDays empty when it does not repeat; 7 is every week
 * @param repeatUntil the last day of the repeats, or empty
 */
public record SaveReminderRequest(@NotNull(message = "Choose the work.") ReminderType reminderType,
		@Schema(nullable = true) @Size(max = 120, message = "Keep the title to 120 characters or fewer.") @Pattern(
				regexp = "\\P{Cc}*", message = "Remove special control characters from the title.") String title,
		@Schema(nullable = true) Long cropCycleId, @Schema(nullable = true) Long plotId,
		@NotNull(message = "Choose the date and time.") Instant dueAt, @Schema(nullable = true) @Min(value = 1,
				message = BAD_REPEAT) @Max(value = RepeatRule.MAX_DAYS, message = BAD_REPEAT) Integer repeatEveryDays,
		@Schema(nullable = true) LocalDate repeatUntil) {

	private static final String BAD_REPEAT = "Enter a whole number of days from 1 to 60.";

	public SaveReminderRequest {
		title = (title != null && !title.isBlank()) ? title.strip() : null;
	}

}
