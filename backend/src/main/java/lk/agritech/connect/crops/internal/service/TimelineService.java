package lk.agritech.connect.crops.internal.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.crops.internal.domain.CycleStatus;
import lk.agritech.connect.crops.internal.domain.ReminderRules;
import lk.agritech.connect.crops.internal.domain.ReminderStatus;
import lk.agritech.connect.crops.internal.domain.TimelineKind;
import lk.agritech.connect.crops.internal.domain.TimelineRules;
import lk.agritech.connect.crops.internal.repository.CropCycleQueries;
import lk.agritech.connect.crops.internal.repository.ExpenseQueries;
import lk.agritech.connect.crops.internal.repository.FarmActivityQueries;
import lk.agritech.connect.crops.internal.repository.HarvestQueries;
import lk.agritech.connect.crops.internal.repository.ReminderQueries;
import lk.agritech.connect.crops.internal.repository.ReminderQueries.Reminder;
import lk.agritech.connect.crops.internal.web.dto.CropCycleResponse;
import lk.agritech.connect.crops.internal.web.dto.StageChangeResponse;
import lk.agritech.connect.crops.internal.web.dto.TimelineItemResponse;
import lk.agritech.connect.crops.internal.web.dto.TimelineResponse;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.PlotSummary;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The farm calendar (ATC-024): one list in date order from the tables of the crops
 * module. It only reads. Days are days in Sri Lanka.
 */
@Service
public class TimelineService {

	/** A stage change and a reminder have a time; what has none comes first. */
	private static final Comparator<TimelineItemResponse> DATE_ORDER = Comparator.comparing(TimelineItemResponse::date)
		.thenComparing(TimelineItemResponse::time, Comparator.nullsFirst(Comparator.naturalOrder()))
		.thenComparing(TimelineItemResponse::kind);

	private final CropCycleService cycles;

	private final CropCycleQueries stages;

	private final FarmActivityQueries activities;

	private final HarvestQueries harvests;

	private final ExpenseQueries expenses;

	private final ReminderQueries reminders;

	private final FarmsApi farms;

	TimelineService(CropCycleService cycles, CropCycleQueries stages, FarmActivityQueries activities,
			HarvestQueries harvests, ExpenseQueries expenses, ReminderQueries reminders, FarmsApi farms) {
		this.cycles = cycles;
		this.stages = stages;
		this.activities = activities;
		this.harvests = harvests;
		this.expenses = expenses;
		this.reminders = reminders;
		this.farms = farms;
	}

	/**
	 * @param cropCycleId only this crop, or null for the whole farm
	 * @throws InvalidInputException when the days do not fit (400)
	 * @throws NotFoundException when the crop is not this farmer's (404)
	 */
	@Transactional(readOnly = true)
	public TimelineResponse find(long farmerId, LocalDate from, LocalDate to, Long cropCycleId) {
		RecordChecks.throwIfAny(TimelineRules.checkDays(from, to));
		CropCycleResponse chosen = (cropCycleId != null) ? this.cycles.get(cropCycleId, farmerId) : null;
		Map<Long, CropCycleResponse> crops = ((chosen != null) ? List.of(chosen) : this.cycles.list(farmerId)).stream()
			.collect(Collectors.toMap(CropCycleResponse::id, Function.identity()));

		List<TimelineItemResponse> items = new ArrayList<>();
		if (!crops.isEmpty()) {
			addPlans(crops.values(), from, to, items);
			addRecords(crops, from, to, items);
		}
		List<TimelineItemResponse> late = addReminders(farmerId, from, to, chosen, crops, items);
		items.sort(DATE_ORDER);
		return new TimelineResponse(late, items);
	}

	private static void addPlans(Collection<CropCycleResponse> crops, LocalDate from, LocalDate to,
			List<TimelineItemResponse> items) {
		LocalDate today = RecordChecks.today();
		for (CropCycleResponse crop : crops) {
			Map<TimelineKind, LocalDate> plan = Map.of(TimelineKind.PLANTING_DATE, crop.plantingDate(),
					TimelineKind.EXPECTED_HARVEST, crop.expectedHarvestDate());
			plan.forEach((kind, date) -> {
				boolean asked = !date.isBefore(from) && !date.isAfter(to);
				if (asked && TimelineRules.showsPlannedDate(date, crop.status(), today)) {
					items.add(TimelineItemResponse.ofPlan(kind, date, crop));
				}
			});
		}
	}

	private void addRecords(Map<Long, CropCycleResponse> crops, LocalDate from, LocalDate to,
			List<TimelineItemResponse> items) {
		Collection<Long> ids = crops.keySet();
		this.stages.listStageChanges(ids, ReminderRules.startOf(from), ReminderRules.startOf(to.plusDays(1)))
			.forEach((stage) -> items.add(TimelineItemResponse.ofStage(ReminderRules.dayOf(stage.row().changedAt()),
					new StageChangeResponse(stage.row().stage(), stage.row().changedAt()),
					crops.get(stage.cycleId()))));
		this.activities.listBetween(ids, from, to)
			.forEach((work) -> items.add(TimelineItemResponse.ofActivity(FarmActivityService.toResponse(work.row()),
					crops.get(work.cycleId()))));
		this.harvests.listBetween(ids, from, to)
			.forEach((harvest) -> items.add(TimelineItemResponse.ofHarvest(HarvestService.toResponse(harvest.row()),
					crops.get(harvest.cycleId()))));
		// The cost of a fertilizer record is already shown with that work
		this.expenses.listBetween(ids, from, to)
			.stream()
			.filter((cost) -> cost.row().productName() == null)
			.forEach((cost) -> items
				.add(TimelineItemResponse.ofExpense(ExpenseService.toResponse(cost.row()), crops.get(cost.cycleId()))));
	}

	/**
	 * Adds the reminders of these days.
	 * @return the late ones, also from other days
	 */
	private List<TimelineItemResponse> addReminders(long farmerId, LocalDate from, LocalDate to,
			CropCycleResponse chosen, Map<Long, CropCycleResponse> crops, List<TimelineItemResponse> items) {
		Map<Long, PlotSummary> plots = this.farms.findOwnedPlots(farmerId)
			.stream()
			.collect(Collectors.toMap(PlotSummary::id, Function.identity()));
		Instant now = Instant.now();
		List<TimelineItemResponse> late = new ArrayList<>();
		this.reminders
			.listForTimeline(farmerId, ReminderRules.startOf(from), ReminderRules.startOf(to.plusDays(1)), now)
			.stream()
			.filter((row) -> chosen == null || isAbout(row.reminder(), chosen))
			.forEach((row) -> {
				Reminder reminder = row.reminder();
				LocalDate day = ReminderRules.dayOf(reminder.dueAt());
				CropCycleResponse crop = (reminder.cropCycleId() != null) ? crops.get(reminder.cropCycleId()) : null;
				TimelineItemResponse item = TimelineItemResponse.ofReminder(day,
						ReminderService.toResponse(row, plots, null), (crop != null) ? crop.variety() : null);
				if (row.status() == ReminderStatus.OPEN && reminder.dueAt().isBefore(now)) {
					late.add(item);
				}
				if (!day.isBefore(from) && !day.isAfter(to)) {
					items.add(item);
				}
			});
		return late;
	}

	/**
	 * A reminder for a whole plot is about every crop that grows there. A finished crop
	 * has only its own.
	 */
	private static boolean isAbout(Reminder reminder, CropCycleResponse crop) {
		if (reminder.cropCycleId() != null) {
			return reminder.cropCycleId() == crop.id();
		}
		return crop.status() == CycleStatus.ACTIVE && reminder.plotId() != null && reminder.plotId() == crop.plotId();
	}

}
