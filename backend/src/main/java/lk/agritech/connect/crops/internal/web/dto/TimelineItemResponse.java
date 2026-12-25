package lk.agritech.connect.crops.internal.web.dto;

import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.internal.domain.CropStage;
import lk.agritech.connect.crops.internal.domain.TimelineKind;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * One entry of the farm calendar (ATC-024). It has the whole record of its kind, so its
 * details open without asking the server again.
 */
@Schema(description = "One entry of my farm calendar. Only the record of its kind is filled in.")
public record TimelineItemResponse(TimelineKind kind, @Schema(description = "The day in Sri Lanka.") LocalDate date,
		@Schema(nullable = true, description = "Only for STAGE_CHANGE and REMINDER.") Instant time,
		@Schema(nullable = true, description = "Empty for a reminder without a crop.") Long cropCycleId,
		@Schema(nullable = true) TranslatedNames crop, @Schema(nullable = true) TranslatedNames variety,
		@Schema(nullable = true, description = "Empty without a plot, or when it was archived.") String plotName,
		@Schema(nullable = true,
				description = "The plan, for PLANTING_DATE and EXPECTED_HARVEST.") CropCycleResponse cycle,
		@Schema(nullable = true) CropStage stage, @Schema(nullable = true) FarmActivityResponse activity,
		@Schema(nullable = true) HarvestResponse harvest, @Schema(nullable = true) ExpenseResponse expense,
		@Schema(nullable = true) ReminderResponse reminder) {

	/** A date of the crop's plan. */
	public static TimelineItemResponse ofPlan(TimelineKind kind, LocalDate date, CropCycleResponse cycle) {
		return ofCrop(kind, date, null, cycle, cycle, null, null, null, null);
	}

	public static TimelineItemResponse ofStage(LocalDate date, StageChangeResponse change, CropCycleResponse cycle) {
		return ofCrop(TimelineKind.STAGE_CHANGE, date, change.changedAt(), cycle, null, change.stage(), null, null,
				null);
	}

	public static TimelineItemResponse ofActivity(FarmActivityResponse activity, CropCycleResponse cycle) {
		return ofCrop(TimelineKind.ACTIVITY, activity.activityDate(), null, cycle, null, null, activity, null, null);
	}

	public static TimelineItemResponse ofHarvest(HarvestResponse harvest, CropCycleResponse cycle) {
		return ofCrop(TimelineKind.HARVEST, harvest.harvestDate(), null, cycle, null, null, null, harvest, null);
	}

	public static TimelineItemResponse ofExpense(ExpenseResponse expense, CropCycleResponse cycle) {
		return ofCrop(TimelineKind.EXPENSE, expense.expenseDate(), null, cycle, null, null, null, null, expense);
	}

	/**
	 * @param variety the variety of its crop, or null
	 */
	public static TimelineItemResponse ofReminder(LocalDate date, ReminderResponse reminder, TranslatedNames variety) {
		return new TimelineItemResponse(TimelineKind.REMINDER, date, reminder.dueAt(), reminder.cropCycleId(),
				reminder.crop(), variety, reminder.plotName(), null, null, null, null, null, reminder);
	}

	private static TimelineItemResponse ofCrop(TimelineKind kind, LocalDate date, Instant time, CropCycleResponse of,
			CropCycleResponse plan, CropStage stage, FarmActivityResponse activity, HarvestResponse harvest,
			ExpenseResponse expense) {
		return new TimelineItemResponse(kind, date, time, of.id(), of.crop(), of.variety(), of.plotName(), plan, stage,
				activity, harvest, expense, null);
	}

}
