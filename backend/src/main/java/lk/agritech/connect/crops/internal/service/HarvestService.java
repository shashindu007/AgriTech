package lk.agritech.connect.crops.internal.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.crops.CropsApi;
import lk.agritech.connect.crops.internal.domain.Amounts;
import lk.agritech.connect.crops.internal.domain.HarvestRules;
import lk.agritech.connect.crops.internal.repository.HarvestQueries;
import lk.agritech.connect.crops.internal.repository.HarvestQueries.Harvest;
import lk.agritech.connect.crops.internal.repository.HarvestQueries.HarvestRow;
import lk.agritech.connect.crops.internal.repository.QualityGradeQueries;
import lk.agritech.connect.crops.internal.web.dto.CropCycleResponse;
import lk.agritech.connect.crops.internal.web.dto.HarvestResponse;
import lk.agritech.connect.crops.internal.web.dto.QualityGradeResponse;
import lk.agritech.connect.crops.internal.web.dto.RecordHarvestRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;
import lk.agritech.connect.shared.masterdata.UnitResponse;
import lk.agritech.connect.shared.masterdata.UnitRules;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What a farmer really harvested from a crop cycle (ATC-022). {@link CropCycleService}
 * checks that the cycle is the farmer's own: one of someone else is "not found" (404).
 */
@Service
public class HarvestService {

	/** Most crops are weighed; some, such as coconuts, are counted. */
	private static final Set<String> HARVEST_KINDS = Set.of(HarvestRules.WEIGHT_KIND, "COUNT");

	private static final String WHOLE_PIECES = "Enter a whole number of pieces.";

	private final CropCycleService cycles;

	private final CropsApi crops;

	private final HarvestQueries harvests;

	private final QualityGradeQueries grades;

	private final MasterDataService masterData;

	HarvestService(CropCycleService cycles, CropsApi crops, HarvestQueries harvests, QualityGradeQueries grades,
			MasterDataService masterData) {
		this.cycles = cycles;
		this.crops = crops;
		this.harvests = harvests;
		this.grades = grades;
		this.masterData = masterData;
	}

	/**
	 * The quality grades a harvest of this crop can have.
	 * @throws NotFoundException when the crop does not exist
	 */
	@Transactional(readOnly = true)
	public List<QualityGradeResponse> listGrades(int cropId) {
		this.crops.findCrop(cropId);
		return this.grades.list(cropId)
			.stream()
			.map((grade) -> new QualityGradeResponse(grade.id(), grade.code(), grade.description()))
			.toList();
	}

	/**
	 * The harvests of a cycle, the latest first. Also for a finished cycle.
	 * @throws NotFoundException when the cycle is not this owner's
	 */
	@Transactional(readOnly = true)
	public List<HarvestResponse> list(long cycleId, long ownerId) {
		this.cycles.getForReading(cycleId, ownerId);
		return this.harvests.list(cycleId).stream().map(HarvestService::toResponse).toList();
	}

	/**
	 * Saves a harvest of an active cycle. A cycle can have many, because some crops are
	 * picked more than once.
	 * @throws NotFoundException when the cycle is not this owner's (404)
	 * @throws InvalidInputException when a value does not fit (400)
	 * @throws ConflictException when the cycle is finished (409)
	 */
	@Transactional
	public HarvestResponse record(long cycleId, long ownerId, RecordHarvestRequest request) {
		BigDecimal quantityKg = check(this.cycles.get(cycleId, ownerId), request);
		Harvest harvest = new Harvest(request.harvestDate(), request.quantity(), request.unitId(), request.gradeId(),
				request.lossQuantity(), request.lossReason(), request.notes());
		long id = this.harvests.insert(cycleId, harvest, quantityKg)
			.orElseThrow(() -> new ConflictException("This crop cycle is finished, so no harvest can be added."));
		return toResponse(this.harvests.get(id));
	}

	/**
	 * Reports every problem at once.
	 * @return the quantity in kilograms, or null when the unit is not a weight
	 */
	private BigDecimal check(CropCycleResponse cycle, RecordHarvestRequest request) {
		List<InvalidField> errors = new ArrayList<>();
		if (!HarvestRules.dateFits(request.harvestDate(), cycle.plantingDate(), RecordChecks.today())) {
			errors.add(new InvalidField("harvestDate", "Choose a date from the planting date until today."));
		}
		if (request.gradeId() != null
				&& this.grades.list(cycle.cropId()).stream().noneMatch((grade) -> grade.id() == request.gradeId())) {
			errors.add(new InvalidField("gradeId", "Choose a grade from the list."));
		}
		Optional<UnitResponse> unit = this.masterData.listUnits(false)
			.stream()
			.filter((row) -> row.id() == request.unitId() && HARVEST_KINDS.contains(row.kind()))
			.findFirst();
		if (unit.isEmpty()) {
			errors.add(new InvalidField("unitId", "Choose a weight unit or pieces from the list."));
		}
		BigDecimal quantityKg = null;
		if (!Amounts.isValidQuantity(request.quantity())) {
			errors.add(new InvalidField("quantity", RecordChecks.BAD_QUANTITY));
		}
		else {
			quantityKg = unit.map((row) -> HarvestRules.toKilograms(request.quantity(), row.kind(), row.toBaseFactor()))
				.orElse(null);
			// For example 0.1 g, which is 0.000 kg, or too many tonnes for the column
			if (!Amounts.isValidQuantity(quantityKg)) {
				errors.add(new InvalidField("quantity", "This amount is too small or too large. Check the unit."));
			}
			String unitKind = unit.map(UnitResponse::kind).orElse(null);
			if (!UnitRules.quantityFits(request.quantity(), unitKind)) {
				errors.add(new InvalidField("quantity", WHOLE_PIECES));
			}
			checkLoss(request, unitKind, errors);
		}
		RecordChecks.throwIfAny(errors);
		return quantityKg;
	}

	private static void checkLoss(RecordHarvestRequest request, String unitKind, List<InvalidField> errors) {
		if (!Amounts.isValidQuantity(request.lossQuantity())) {
			errors.add(new InvalidField("lossQuantity", RecordChecks.BAD_QUANTITY));
		}
		else if (!HarvestRules.lossFits(request.quantity(), request.lossQuantity())) {
			errors.add(new InvalidField("lossQuantity", "The loss cannot be more than the quantity harvested."));
		}
		else if (!UnitRules.quantityFits(request.lossQuantity(), unitKind)) {
			errors.add(new InvalidField("lossQuantity", WHOLE_PIECES));
		}
	}

	static HarvestResponse toResponse(HarvestRow row) {
		Harvest harvest = row.harvest();
		return new HarvestResponse(row.id(), harvest.date(), harvest.quantity(), harvest.unitId(), row.unit(),
				harvest.gradeId(), row.gradeCode(), harvest.lossQuantity(), harvest.lossReason(), harvest.notes());
	}

}
