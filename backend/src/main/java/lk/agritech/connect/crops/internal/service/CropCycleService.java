package lk.agritech.connect.crops.internal.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.crops.internal.domain.Amounts;
import lk.agritech.connect.crops.internal.domain.CropCycleRules;
import lk.agritech.connect.crops.internal.domain.CropStage;
import lk.agritech.connect.crops.internal.domain.CycleStatus;
import lk.agritech.connect.crops.internal.repository.CropCycleQueries;
import lk.agritech.connect.crops.internal.repository.CropCycleQueries.CropCycleRow;
import lk.agritech.connect.crops.internal.repository.CropCycleQueries.Plan;
import lk.agritech.connect.crops.internal.repository.CropQueries;
import lk.agritech.connect.crops.internal.repository.HarvestQueries;
import lk.agritech.connect.crops.internal.web.dto.CreateCropCycleRequest;
import lk.agritech.connect.crops.internal.web.dto.CropCycleResponse;
import lk.agritech.connect.crops.internal.web.dto.PreviousCropResponse;
import lk.agritech.connect.crops.internal.web.dto.StageChangeResponse;
import lk.agritech.connect.crops.internal.web.dto.UpdateCropCycleRequest;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.OwnedPlot;
import lk.agritech.connect.farms.PlotSummary;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A farmer's crop cycles (ATC-016). A cycle belongs to the farmer of its plot, so every
 * method asks {@link FarmsApi} for the plot: a cycle or plot of someone else is "not
 * found" (404).
 */
@Service
public class CropCycleService {

	/** Crops are planned by weight (units.kind), like the harvest totals. */
	private static final String WEIGHT_KIND = "WEIGHT";

	private static final String FINISHED = "This crop cycle is finished, so it cannot be changed.";

	private static final Comparator<CropCycleResponse> LATEST_PLANTING_FIRST = Comparator
		.comparing(CropCycleResponse::plantingDate)
		.thenComparing(CropCycleResponse::id)
		.reversed();

	private final CropCycleQueries cycles;

	private final CropQueries crops;

	private final HarvestQueries harvests;

	private final MasterDataService masterData;

	private final FarmsApi farms;

	CropCycleService(CropCycleQueries cycles, CropQueries crops, HarvestQueries harvests, MasterDataService masterData,
			FarmsApi farms) {
		this.cycles = cycles;
		this.crops = crops;
		this.harvests = harvests;
		this.masterData = masterData;
		this.farms = farms;
	}

	/** The cycles on all my plots in use: active ones first, then the latest planting. */
	@Transactional(readOnly = true)
	public List<CropCycleResponse> list(long ownerId) {
		Map<Long, PlotSummary> plots = this.farms.findOwnedPlots(ownerId)
			.stream()
			.collect(Collectors.toMap(PlotSummary::id, Function.identity()));
		return this.cycles.listForPlots(plots.keySet())
			.stream()
			.map((cycle) -> toResponse(cycle, plots.get(cycle.plotId()).name(), false))
			.toList();
	}

	/**
	 * My previous crops (ATC-025), the latest planting first: the finished ones, and
	 * every crop on a plot I removed.
	 */
	@Transactional(readOnly = true)
	public List<PreviousCropResponse> history(long ownerId) {
		Map<Long, OwnedPlot> plots = this.farms.findOwnedPlotsWithRemoved(ownerId)
			.stream()
			.collect(Collectors.toMap(OwnedPlot::id, Function.identity()));
		List<CropCycleResponse> previous = this.cycles.listForPlots(plots.keySet())
			.stream()
			.map((cycle) -> toResponse(cycle, plots.get(cycle.plotId())))
			.filter((cycle) -> cycle.status() != CycleStatus.ACTIVE)
			.sorted(LATEST_PLANTING_FIRST)
			.toList();
		Map<Long, Instant> finished = this.cycles
			.findFinishTimes(previous.stream().map(CropCycleResponse::id).toList());
		return previous.stream()
			.map((cycle) -> PreviousCropResponse.of(cycle, finished.get(cycle.id()),
					plots.get(cycle.plotId()).removed()))
			.toList();
	}

	/**
	 * A cycle on a plot in use. Everything that saves something for a cycle asks this
	 * first, so nothing is saved for a removed plot.
	 * @throws NotFoundException when there is no such cycle, it is not this owner's or
	 * its plot was removed
	 */
	@Transactional(readOnly = true)
	public CropCycleResponse get(long cycleId, long ownerId) {
		CropCycleRow cycle = this.cycles.find(cycleId).orElseThrow(CropCycleService::notFound);
		PlotSummary plot = this.farms.findOwnedPlot(cycle.plotId(), ownerId).orElseThrow(CropCycleService::notFound);
		return toResponse(cycle, plot.name(), false);
	}

	/**
	 * A cycle to look at only: also one on a plot that was removed, so its records stay
	 * available (ATC-025).
	 * @throws NotFoundException when there is no such cycle or it is not this owner's
	 */
	@Transactional(readOnly = true)
	public CropCycleResponse getForReading(long cycleId, long ownerId) {
		CropCycleRow cycle = this.cycles.find(cycleId).orElseThrow(CropCycleService::notFound);
		return this.farms.findOwnedPlotsWithRemoved(ownerId)
			.stream()
			.filter((plot) -> plot.id() == cycle.plotId())
			.findFirst()
			.map((plot) -> toResponse(cycle, plot))
			.orElseThrow(CropCycleService::notFound);
	}

	/**
	 * Saves a new cycle in its first stage, and that stage with today's date (ATC-017).
	 * @throws NotFoundException when the plot is not this owner's (404)
	 * @throws InvalidInputException when the crop, variety, unit, dates or quantity do
	 * not fit (400)
	 */
	@Transactional
	public CropCycleResponse create(long ownerId, CreateCropCycleRequest request) {
		if (this.farms.findOwnedPlot(request.plotId(), ownerId).isEmpty()) {
			throw new NotFoundException("Plot");
		}
		List<InvalidField> errors = new ArrayList<>();
		if (this.crops.findCrop(request.cropId()).filter((crop) -> crop.active()).isEmpty()) {
			errors.add(new InvalidField("cropId", "Choose a crop from the list."));
		}
		Plan plan = checkedPlan(request.plan(), request.cropId(), null, errors);
		CropStage firstStage = CropStage.LAND_PREP;
		long cycleId = this.cycles.insert(request.plotId(), request.cropId(), firstStage, plan);
		this.cycles.insertStageChange(cycleId, firstStage, ownerId);
		return get(cycleId, ownerId);
	}

	/**
	 * Changes the plan of an active cycle. The planting date cannot move past a harvest
	 * that is already saved (ATC-022).
	 * @throws NotFoundException when the cycle is not this owner's (404)
	 * @throws ConflictException when the cycle is completed or abandoned (409)
	 * @throws InvalidInputException when the variety, unit, dates or quantity do not fit
	 * (400)
	 */
	@Transactional
	public CropCycleResponse update(long cycleId, long ownerId, UpdateCropCycleRequest request) {
		CropCycleResponse now = get(cycleId, ownerId);
		if (now.status() != CycleStatus.ACTIVE) {
			throw new ConflictException(FINISHED);
		}
		List<InvalidField> errors = new ArrayList<>();
		checkPlantedBeforeHarvests(cycleId, request.plantingDate(), errors);
		Plan plan = checkedPlan(request, now.cropId(), now, errors);
		if (!this.cycles.updateActive(cycleId, plan)) {
			throw new ConflictException(FINISHED);
		}
		return get(cycleId, ownerId);
	}

	/**
	 * The stages the cycle went through, with their dates, the oldest first (ATC-017).
	 * @throws NotFoundException when the cycle is not this owner's
	 */
	@Transactional(readOnly = true)
	public List<StageChangeResponse> stageChanges(long cycleId, long ownerId) {
		getForReading(cycleId, ownerId);
		return this.cycles.listStageChanges(cycleId)
			.stream()
			.map((change) -> new StageChangeResponse(change.stage(), change.changedAt()))
			.toList();
	}

	/**
	 * Moves an active cycle to another stage and saves the date (ATC-017). Any other
	 * stage is allowed, also an earlier one, so a wrong choice can be corrected. The
	 * completed stage finishes the cycle.
	 * @throws NotFoundException when the cycle is not this owner's (404)
	 * @throws ConflictException when the cycle is finished or already in this stage (409)
	 */
	@Transactional
	public CropCycleResponse changeStage(long cycleId, long ownerId, CropStage stage) {
		CropCycleRules.checkStageCanChange(get(cycleId, ownerId).status());
		if (!this.cycles.changeStage(cycleId, stage, CropCycleRules.statusAfter(stage))) {
			throw new ConflictException("This crop is already in this stage. Choose another stage.");
		}
		this.cycles.insertStageChange(cycleId, stage, ownerId);
		return get(cycleId, ownerId);
	}

	private void checkPlantedBeforeHarvests(long cycleId, LocalDate plantingDate, List<InvalidField> errors) {
		this.harvests.firstDate(cycleId)
			.filter((firstHarvest) -> plantingDate.isAfter(firstHarvest))
			.ifPresent((firstHarvest) -> errors
				.add(new InvalidField("plantingDate", "The planting date cannot be after the first harvest ("
						+ firstHarvest + "). Choose that date or an earlier one.")));
	}

	/**
	 * Checks what needs two fields or the database, and reports every problem at once.
	 * @param now the cycle before the change: it may keep a variety or unit that was
	 * deactivated later; null for a new cycle
	 * @param errors problems already found
	 */
	private Plan checkedPlan(UpdateCropCycleRequest plan, int cropId, CropCycleResponse now,
			List<InvalidField> errors) {
		if (!CropCycleRules.harvestNotBeforePlanting(plan.plantingDate(), plan.expectedHarvestDate())) {
			errors.add(new InvalidField("expectedHarvestDate",
					"The harvest date cannot be before the planting date. Choose a later date."));
		}
		Integer varietyId = plan.varietyId();
		if (varietyId != null && !varietyFits(varietyId, cropId, (now != null) ? now.varietyId() : null)) {
			errors.add(new InvalidField("varietyId", "Choose a variety of this crop from the list."));
		}
		if (!Amounts.isValidQuantity(plan.plannedQuantity())) {
			errors.add(new InvalidField("plannedQuantity", "Enter a number above 0, with up to 3 decimals."));
		}
		if (!CropCycleRules.quantityHasUnit(plan.plannedQuantity(), plan.plannedUnitId())) {
			errors.add(new InvalidField("plannedUnitId", "Choose the unit."));
		}
		// A unit without a quantity means nothing, so it is not saved
		Short unitId = (plan.plannedQuantity() != null) ? plan.plannedUnitId() : null;
		if (unitId != null && !unitFits(unitId, (now != null) ? now.plannedUnitId() : null)) {
			errors.add(new InvalidField("plannedUnitId", "Choose a weight unit from the list."));
		}
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
		return new Plan(varietyId, plan.season(), plan.plantingDate(), plan.expectedHarvestDate(),
				plan.plannedQuantity(), unitId, plan.notes());
	}

	private boolean varietyFits(int varietyId, int cropId, Integer currentId) {
		return this.crops.findVariety(varietyId)
			.filter((variety) -> variety.cropId() == cropId)
			.filter((variety) -> variety.active() || Integer.valueOf(varietyId).equals(currentId))
			.isPresent();
	}

	private boolean unitFits(short unitId, Short currentId) {
		return this.masterData.listUnits(true)
			.stream()
			.filter((unit) -> unit.id() == unitId && WEIGHT_KIND.equals(unit.kind()))
			.anyMatch((unit) -> unit.active() || Short.valueOf(unitId).equals(currentId));
	}

	private static CropCycleResponse toResponse(CropCycleRow cycle, OwnedPlot plot) {
		return toResponse(cycle, plot.name(), plot.removed());
	}

	private static CropCycleResponse toResponse(CropCycleRow cycle, String plotName, boolean plotRemoved) {
		Plan plan = cycle.plan();
		return new CropCycleResponse(cycle.id(), cycle.plotId(), plotName, cycle.cropId(), cycle.crop(),
				plan.varietyId(), cycle.variety(), plan.season(), plan.plantingDate(), plan.expectedHarvestDate(),
				plan.plannedQuantity(), plan.plannedUnitId(), cycle.plannedUnit(), cycle.stage(),
				CropCycleRules.shownStatus(cycle.status(), plotRemoved), plan.notes());
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Crop cycle");
	}

}
