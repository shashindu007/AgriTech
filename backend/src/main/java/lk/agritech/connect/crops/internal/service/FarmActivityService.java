package lk.agritech.connect.crops.internal.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.crops.internal.domain.ActivityType;
import lk.agritech.connect.crops.internal.domain.Amounts;
import lk.agritech.connect.crops.internal.domain.ExpenseCategory;
import lk.agritech.connect.crops.internal.domain.InputType;
import lk.agritech.connect.crops.internal.repository.ExpenseQueries;
import lk.agritech.connect.crops.internal.repository.FarmActivityQueries;
import lk.agritech.connect.crops.internal.repository.FarmActivityQueries.ActivityRow;
import lk.agritech.connect.crops.internal.repository.FarmActivityQueries.Fertilizer;
import lk.agritech.connect.crops.internal.repository.FarmActivityQueries.Work;
import lk.agritech.connect.crops.internal.repository.InputUsageQueries;
import lk.agritech.connect.crops.internal.web.dto.FarmActivityResponse;
import lk.agritech.connect.crops.internal.web.dto.FertilizerUseResponse;
import lk.agritech.connect.crops.internal.web.dto.RecordActivityRequest;
import lk.agritech.connect.crops.internal.web.dto.RecordFertilizerRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The work a farmer did for a crop cycle (ATC-018), also the fertilizer they used
 * (ATC-019). {@link CropCycleService} checks that the cycle is the farmer's own: one of
 * someone else is "not found" (404).
 */
@Service
public class FarmActivityService {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private static final String VOLUME_KIND = "VOLUME";

	/** Fertilizer is measured by weight, or by volume when it is a liquid. */
	private static final Set<String> FERTILIZER_KINDS = Set.of("WEIGHT", VOLUME_KIND);

	private static final String BAD_QUANTITY = "Enter a number above 0, with up to 3 decimals.";

	private final CropCycleService cycles;

	private final FarmActivityQueries activities;

	private final InputUsageQueries usages;

	private final ExpenseQueries expenses;

	private final MasterDataService masterData;

	FarmActivityService(CropCycleService cycles, FarmActivityQueries activities, InputUsageQueries usages,
			ExpenseQueries expenses, MasterDataService masterData) {
		this.cycles = cycles;
		this.activities = activities;
		this.usages = usages;
		this.expenses = expenses;
		this.masterData = masterData;
	}

	/**
	 * The work done for a cycle, the latest first. Also for a finished cycle.
	 * @throws NotFoundException when the cycle is not this owner's
	 */
	@Transactional(readOnly = true)
	public List<FarmActivityResponse> list(long cycleId, long ownerId) {
		this.cycles.get(cycleId, ownerId);
		return this.activities.list(cycleId).stream().map(FarmActivityService::toResponse).toList();
	}

	/**
	 * Saves work done for an active cycle. It may be before the planting date, because
	 * preparing the land is work too.
	 * @throws NotFoundException when the cycle is not this owner's (404)
	 * @throws InvalidInputException when the date, water amount or unit do not fit (400)
	 * @throws ConflictException when the cycle is finished (409)
	 */
	@Transactional
	public FarmActivityResponse record(long cycleId, long ownerId, RecordActivityRequest activity) {
		this.cycles.get(cycleId, ownerId);
		check(activity);
		Work work = new Work(activity.activityType(), activity.activityDate(), activity.waterAmount(),
				activity.waterUnitId(), activity.notes());
		return toResponse(this.activities.get(insert(cycleId, work)));
	}

	/**
	 * Saves used fertilizer as a fertilizing activity. A cost is saved as an expense of
	 * the same activity, so the crop's costs are all in one place. All or nothing: one
	 * transaction.
	 * @throws NotFoundException when the cycle is not this owner's (404)
	 * @throws InvalidInputException when the date, amount, unit or cost do not fit (400)
	 * @throws ConflictException when the cycle is finished (409)
	 */
	@Transactional
	public FarmActivityResponse recordFertilizer(long cycleId, long ownerId, RecordFertilizerRequest use) {
		this.cycles.get(cycleId, ownerId);
		check(use);
		long activityId = insert(cycleId, new Work(ActivityType.FERTILIZING, use.applicationDate(), null, null, null));
		Long expenseId = (use.costLkr() != null) ? this.expenses.insert(cycleId, activityId, ExpenseCategory.FERTILIZER,
				use.costLkr(), use.applicationDate()) : null;
		this.usages.insert(activityId, InputType.FERTILIZER, use.productName(), use.quantity(), use.unitId(),
				expenseId);
		return toResponse(this.activities.get(activityId));
	}

	private long insert(long cycleId, Work work) {
		return this.activities.insert(cycleId, work)
			.orElseThrow(() -> new ConflictException("This crop cycle is finished, so no work can be added."));
	}

	/** Reports every problem at once. */
	private void check(RecordActivityRequest activity) {
		List<InvalidField> errors = new ArrayList<>();
		if (activity.activityType() == ActivityType.FERTILIZING) {
			errors.add(new InvalidField("activityType", "Save fertilizer with its type and amount."));
		}
		checkDate("activityDate", activity.activityDate(), errors);
		if (activity.waterAmount() == null) {
			if (activity.waterUnitId() != null) {
				errors.add(new InvalidField("waterAmount", "Enter the water amount, or leave out its unit."));
			}
		}
		else if (activity.activityType() != ActivityType.WATERING) {
			errors.add(new InvalidField("waterAmount", "Only watering can have a water amount."));
		}
		else {
			checkWater(activity, errors);
		}
		throwIfAny(errors);
	}

	private void check(RecordFertilizerRequest use) {
		List<InvalidField> errors = new ArrayList<>();
		if (!Amounts.isValidQuantity(use.quantity())) {
			errors.add(new InvalidField("quantity", BAD_QUANTITY));
		}
		if (!isActiveUnit(use.unitId(), FERTILIZER_KINDS)) {
			errors.add(new InvalidField("unitId", "Choose a weight or volume unit from the list."));
		}
		checkDate("applicationDate", use.applicationDate(), errors);
		if (!Amounts.isValidMoney(use.costLkr())) {
			errors.add(new InvalidField("costLkr", "Enter an amount in Rs above 0, with up to 2 decimals."));
		}
		throwIfAny(errors);
	}

	private static void checkDate(String field, LocalDate date, List<InvalidField> errors) {
		if (date.isAfter(LocalDate.now(SRI_LANKA))) {
			errors.add(new InvalidField(field, "The date cannot be in the future. Choose today or earlier."));
		}
	}

	private static void throwIfAny(List<InvalidField> errors) {
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
	}

	private boolean isActiveUnit(short unitId, Set<String> kinds) {
		return this.masterData.listUnits(false)
			.stream()
			.anyMatch((unit) -> unit.id() == unitId && kinds.contains(unit.kind()));
	}

	private void checkWater(RecordActivityRequest activity, List<InvalidField> errors) {
		if (!Amounts.isValidQuantity(activity.waterAmount())) {
			errors.add(new InvalidField("waterAmount", BAD_QUANTITY));
		}
		if (activity.waterUnitId() == null) {
			errors.add(new InvalidField("waterUnitId", "Choose the unit."));
		}
		else if (!isActiveUnit(activity.waterUnitId(), Set.of(VOLUME_KIND))) {
			errors.add(new InvalidField("waterUnitId", "Choose a volume unit from the list, for example litre."));
		}
	}

	private static FarmActivityResponse toResponse(ActivityRow row) {
		Work work = row.work();
		Fertilizer used = row.fertilizer();
		FertilizerUseResponse fertilizer = (used != null) ? new FertilizerUseResponse(used.productName(),
				used.quantity(), used.unitId(), used.unit(), used.costLkr()) : null;
		return new FarmActivityResponse(row.id(), work.type(), work.date(), work.waterAmount(), work.waterUnitId(),
				row.waterUnit(), work.notes(), fertilizer);
	}

}
