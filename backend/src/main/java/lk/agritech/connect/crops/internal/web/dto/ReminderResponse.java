package lk.agritech.connect.crops.internal.web.dto;

import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.internal.domain.ReminderStatus;
import lk.agritech.connect.crops.internal.domain.ReminderType;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** One of the farmer's reminders (ATC-036), with the names the screen shows. */
@Schema(description = "One of my task reminders. When it repeats, this is the next one.")
public record ReminderResponse(long id, ReminderType reminderType,
		@Schema(nullable = true, description = "Empty: show the name of the type.") String title,
		@Schema(nullable = true) Long cropCycleId, @Schema(nullable = true) TranslatedNames crop,
		@Schema(nullable = true) Long plotId,
		@Schema(nullable = true, description = "Empty without a plot, or when it was archived.") String plotName,
		@Schema(nullable = true,
				description = "The district of the plot, for its weather forecast (ATC-037). "
						+ "Empty without a plot, or when it was archived.") Integer districtId,
		@Schema(description = "False when the crop is finished or the plot was archived. "
				+ "Then it does not repeat any more.") boolean placeInUse,
		Instant dueAt, @Schema(nullable = true, description = "7 is every week.") Integer repeatEveryDays,
		@Schema(nullable = true) LocalDate repeatUntil, ReminderStatus status,
		@Schema(nullable = true, description = "What we did or will do to tell the farmer (ATC-089). "
				+ "Empty when there is nothing to say, and always in the farm history.") ReminderNoticeResponse notice) {

}
