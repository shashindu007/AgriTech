package lk.agritech.connect.crops.internal.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import lk.agritech.connect.crops.internal.domain.ActivityType;
import lk.agritech.connect.crops.internal.domain.Amounts;
import lk.agritech.connect.crops.internal.repository.FarmActivityQueries;
import lk.agritech.connect.crops.internal.repository.FarmActivityQueries.ActivityRow;
import lk.agritech.connect.crops.internal.repository.FarmActivityQueries.Work;
import lk.agritech.connect.crops.internal.web.dto.FarmActivityResponse;
import lk.agritech.connect.crops.internal.web.dto.RecordActivityRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The work a farmer did for a crop cycle (ATC-018). {@link CropCycleService} checks that
 * the cycle is the farmer's own: one of someone else is "not found" (404).
 */
@Service
public class FarmActivityService {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private static final String VOLUME_KIND = "VOLUME";

	private final CropCycleService cycles;

	private final FarmActivityQueries activities;

	private final MasterDataService masterData;

	FarmActivityService(CropCycleService cycles, FarmActivityQueries activities, MasterDataService masterData) {
		this.cycles = cycles;
		this.activities = activities;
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
		long id = this.activities.insert(cycleId, work)
			.orElseThrow(() -> new ConflictException("This crop cycle is finished, so no work can be added."));
		return toResponse(this.activities.get(id));
	}

	/** Reports every problem at once. */
	private void check(RecordActivityRequest activity) {
		List<InvalidField> errors = new ArrayList<>();
		if (activity.activityDate().isAfter(LocalDate.now(SRI_LANKA))) {
			errors.add(new InvalidField("activityDate", "The date cannot be in the future. Choose today or earlier."));
		}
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
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
	}

	private void checkWater(RecordActivityRequest activity, List<InvalidField> errors) {
		if (!Amounts.isValidQuantity(activity.waterAmount())) {
			errors.add(new InvalidField("waterAmount", "Enter a number above 0, with up to 3 decimals."));
		}
		if (activity.waterUnitId() == null) {
			errors.add(new InvalidField("waterUnitId", "Choose the unit."));
		}
		else if (this.masterData.listUnits(false)
			.stream()
			.noneMatch((unit) -> unit.id() == activity.waterUnitId() && VOLUME_KIND.equals(unit.kind()))) {
			errors.add(new InvalidField("waterUnitId", "Choose a volume unit from the list, for example litre."));
		}
	}

	private static FarmActivityResponse toResponse(ActivityRow row) {
		Work work = row.work();
		return new FarmActivityResponse(row.id(), work.type(), work.date(), work.waterAmount(), work.waterUnitId(),
				row.waterUnit(), work.notes());
	}

}
