package lk.agritech.connect.crops.internal.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.crops.GrowingCrop;
import lk.agritech.connect.crops.HarvestStock;
import lk.agritech.connect.crops.HarvestsApi;
import lk.agritech.connect.crops.internal.domain.CycleStatus;
import lk.agritech.connect.crops.internal.repository.HarvestQueries;
import lk.agritech.connect.crops.internal.repository.HarvestQueries.StockRow;
import lk.agritech.connect.crops.internal.web.dto.CropCycleResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.UnitRules;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Answers the marketplace about a farmer's produce (ATC-054). {@link CropCycleService}
 * gives only the farmer's own crops, so everything here is limited to them.
 */
@Service
@Transactional(readOnly = true)
class HarvestStockService implements HarvestsApi {

	private final CropCycleService cycles;

	private final HarvestQueries harvests;

	HarvestStockService(CropCycleService cycles, HarvestQueries harvests) {
		this.cycles = cycles;
		this.harvests = harvests;
	}

	@Override
	public List<HarvestStock> findStock(long ownerId) {
		Map<Long, CropCycleResponse> mine = cyclesOf(ownerId);
		return this.harvests.listStock(mine.keySet())
			.stream()
			.map((row) -> toStock(row, mine.get(row.cycleId())))
			.toList();
	}

	@Override
	public List<GrowingCrop> findGrowingCrops(long ownerId) {
		return this.cycles.list(ownerId)
			.stream()
			.filter((cycle) -> cycle.status() == CycleStatus.ACTIVE)
			.map((cycle) -> new GrowingCrop(cycle.id(), cycle.plotId(), cycle.plotName(), cycle.cropId(), cycle.crop(),
					cycle.varietyId(), cycle.variety(), cycle.expectedHarvestDate(), cycle.plannedQuantity(),
					cycle.plannedUnitId()))
			.toList();
	}

	@Override
	public Optional<GrowingCrop> findGrowingCrop(long cropCycleId, long ownerId) {
		return findGrowingCrops(ownerId).stream().filter((crop) -> crop.cropCycleId() == cropCycleId).findFirst();
	}

	@Override
	@Transactional
	public HarvestStock commit(long harvestId, long ownerId, BigDecimal quantity) {
		Map<Long, CropCycleResponse> mine = cyclesOf(ownerId);
		if (!UnitRules.quantityFits(quantity, find(harvestId, mine).unitKind())) {
			throw new InvalidInputException(List.of(new InvalidField("quantity", "Enter a whole number of pieces.")));
		}
		boolean kept = this.harvests.commit(harvestId, quantity);
		StockRow now = find(harvestId, mine);
		if (!kept) {
			throw new ConflictException((now.available().signum() > 0)
					? "Only " + now.available().stripTrailingZeros().toPlainString() + " " + now.unit().nameEn()
							+ " of this harvest is left. Lower the quantity."
					: "Everything from this harvest is already in listings.");
		}
		return toStock(now, mine.get(now.cycleId()));
	}

	@Override
	@Transactional
	public void release(long harvestId, BigDecimal quantity) {
		if (!this.harvests.release(harvestId, quantity)) {
			// Never the farmer's mistake: a listing gives back only what it has kept
			throw new IllegalStateException("Harvest " + harvestId + " has less than this in listings");
		}
	}

	@Override
	public Optional<Long> findCropCycleId(long harvestId) {
		return this.harvests.findCycleId(harvestId);
	}

	private StockRow find(long harvestId, Map<Long, CropCycleResponse> mine) {
		return this.harvests.findStock(harvestId, mine.keySet()).orElseThrow(() -> new NotFoundException("Harvest"));
	}

	private Map<Long, CropCycleResponse> cyclesOf(long ownerId) {
		return this.cycles.list(ownerId).stream().collect(Collectors.toMap(CropCycleResponse::id, Function.identity()));
	}

	private static HarvestStock toStock(StockRow row, CropCycleResponse cycle) {
		return new HarvestStock(row.id(), cycle.plotId(), cycle.cropId(), cycle.crop(), cycle.varietyId(),
				cycle.variety(), row.gradeId(), row.gradeCode(), row.date(), row.available(), row.unitId(), row.unit());
	}

}
