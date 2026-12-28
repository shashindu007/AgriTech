package lk.agritech.connect.finance.internal.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.crops.CropResponse;
import lk.agritech.connect.crops.CropsApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.OwnedPlot;
import lk.agritech.connect.finance.internal.repository.CycleSummaryQueries;
import lk.agritech.connect.finance.internal.repository.CycleSummaryQueries.SummaryRow;
import lk.agritech.connect.finance.internal.web.dto.CategoryCost;
import lk.agritech.connect.finance.internal.web.dto.CycleCostsResponse;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Expense and income totals of a farmer's crop cycles (ATC-026, ATC-027) and the
 * estimated result, income minus costs (ATC-028), from the {@code crop_cycle_summary}
 * view. Only cycles on the farmer's own plots, also removed ones, because an old crop's
 * costs still count. A cycle of someone else is "not found" (404).
 */
@Service
public class CostSummaryService {

	/** Largest first; the same amount keeps the order of the category list. */
	private static final Comparator<CategoryCost> LARGEST_FIRST = Comparator
		.comparing(CategoryCost::amountLkr, Comparator.reverseOrder())
		.thenComparing(CategoryCost::category);

	private final CycleSummaryQueries summaries;

	private final FarmsApi farms;

	private final CropsApi crops;

	CostSummaryService(CycleSummaryQueries summaries, FarmsApi farms, CropsApi crops) {
		this.summaries = summaries;
		this.farms = farms;
		this.crops = crops;
	}

	/** All my crops with their totals: growing ones first, then the newest planting. */
	@Transactional(readOnly = true)
	public List<CycleCostsResponse> list(long ownerId) {
		Map<Long, OwnedPlot> plots = plotsOf(ownerId);
		List<SummaryRow> rows = this.summaries.list(plots.keySet());
		if (rows.isEmpty()) {
			return List.of();
		}
		Map<Integer, TranslatedNames> cropNames = cropNames();
		return rows.stream().map((row) -> toResponse(row, plots.get(row.plotId()), cropNames)).toList();
	}

	/**
	 * @throws NotFoundException when the cycle does not exist or is not on this owner's
	 * plots
	 */
	@Transactional(readOnly = true)
	public CycleCostsResponse get(long cycleId, long ownerId) {
		Map<Long, OwnedPlot> plots = plotsOf(ownerId);
		SummaryRow row = this.summaries.find(cycleId, plots.keySet())
			.orElseThrow(() -> new NotFoundException("Crop cycle"));
		return toResponse(row, plots.get(row.plotId()), cropNames());
	}

	private Map<Long, OwnedPlot> plotsOf(long ownerId) {
		return this.farms.findOwnedPlotsWithRemoved(ownerId)
			.stream()
			.collect(Collectors.toMap(OwnedPlot::id, Function.identity()));
	}

	/** Also deactivated crops: an old cycle keeps its crop's name. */
	private Map<Integer, TranslatedNames> cropNames() {
		return this.crops.listCrops(true)
			.stream()
			.collect(Collectors.toMap(CropResponse::id,
					(crop) -> new TranslatedNames(crop.nameEn(), crop.nameSi(), crop.nameTa())));
	}

	static CycleCostsResponse toResponse(SummaryRow row, OwnedPlot plot, Map<Integer, TranslatedNames> cropNames) {
		return new CycleCostsResponse(row.cropCycleId(), cropNames.get(row.cropId()), row.plotId(), plot.name(),
				plot.removed(), row.status(), row.plantingDate(), row.totalLkr(), row.expenseCount(), categories(row),
				row.firstExpenseDate(), row.lastExpenseDate(), row.incomeTotalLkr(), row.incomeCount(),
				row.resultLkr());
	}

	/** Only the kinds of cost with money spent, the largest first. */
	static List<CategoryCost> categories(SummaryRow row) {
		return row.byCategory()
			.entrySet()
			.stream()
			.filter((entry) -> entry.getValue().compareTo(BigDecimal.ZERO) > 0)
			.map((entry) -> new CategoryCost(entry.getKey(), entry.getValue()))
			.sorted(LARGEST_FIRST)
			.toList();
	}

}
