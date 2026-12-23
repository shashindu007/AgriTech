package lk.agritech.connect.crops.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** A reminder that was marked as done or skipped (ATC-036). */
@Schema(description = "The closed reminder, and the next one when it repeats.")
public record FinishedReminderResponse(ReminderResponse reminder, @Schema(nullable = true) ReminderResponse next) {

}
