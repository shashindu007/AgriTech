package lk.agritech.connect.finance.internal.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.finance.internal.domain.CostCategory;
import lk.agritech.connect.finance.internal.domain.IncomeSource;
import lk.agritech.connect.finance.internal.domain.SummaryRules;
import lk.agritech.connect.finance.internal.repository.MoneyEntryQueries;
import lk.agritech.connect.finance.internal.repository.MoneyEntryQueries.EntryTotal;
import lk.agritech.connect.finance.internal.repository.MoneyEntryQueries.Kind;
import lk.agritech.connect.finance.internal.web.dto.CategoryCost;
import lk.agritech.connect.finance.internal.web.dto.CropMoney;
import lk.agritech.connect.finance.internal.web.dto.CycleCostsResponse;
import lk.agritech.connect.finance.internal.web.dto.MoneySummaryResponse;
import lk.agritech.connect.finance.internal.web.dto.SourceIncome;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A farmer's costs and income between two days (ATC-030), for all crops or one.
 * {@link CostSummaryService} knows which crops are the farmer's own, also on removed
 * plots.
 */
@Service
public class MoneySummaryService {

	/** The newest planting first; income without a crop is last. */
	private static final Comparator<CropMoney> NEWEST_FIRST = Comparator
		.comparing(CropMoney::plantingDate, Comparator.nullsLast(Comparator.reverseOrder()))
		.thenComparing(CropMoney::cropCycleId, Comparator.nullsLast(Comparator.reverseOrder()));

	private final MoneyEntryQueries entries;

	private final CostSummaryService cycles;

	MoneySummaryService(MoneyEntryQueries entries, CostSummaryService cycles) {
		this.entries = entries;
		this.cycles = cycles;
	}

	/**
	 * @param cropCycleId only this crop, or null for everything
	 * @throws InvalidInputException when the days are not right (400)
	 * @throws NotFoundException when the crop cycle is not this farmer's (404)
	 */
	@Transactional(readOnly = true)
	public MoneySummaryResponse find(long farmerId, LocalDate from, LocalDate to, Long cropCycleId) {
		List<InvalidField> problems = SummaryRules.checkDays(from, to);
		if (!problems.isEmpty()) {
			throw new InvalidInputException(problems);
		}
		Map<Long, CycleCostsResponse> mine = this.cycles.list(farmerId)
			.stream()
			.collect(Collectors.toMap(CycleCostsResponse::cropCycleId, Function.identity()));
		if (cropCycleId != null && !mine.containsKey(cropCycleId)) {
			throw new NotFoundException("Crop cycle");
		}
		return toResponse(from, to, this.entries.totals(farmerId, mine.keySet(), cropCycleId, from, to), mine);
	}

	private static MoneySummaryResponse toResponse(LocalDate from, LocalDate to, List<EntryTotal> all,
			Map<Long, CycleCostsResponse> mine) {
		List<EntryTotal> costs = only(Kind.COST, all);
		List<EntryTotal> income = only(Kind.INCOME, all);
		return new MoneySummaryResponse(from, to, sum(costs), count(costs), byCategory(costs), sum(income),
				count(income), bySource(income), result(costs, income), byCrop(all, mine));
	}

	/** The same order as on the costs page: largest first, then the category list. */
	private static List<CategoryCost> byCategory(List<EntryTotal> costs) {
		return byType(costs).entrySet()
			.stream()
			.map((entry) -> new CategoryCost(CostCategory.valueOf(entry.getKey()), entry.getValue()))
			.sorted(CostSummaryService.LARGEST_FIRST)
			.toList();
	}

	private static List<SourceIncome> bySource(List<EntryTotal> income) {
		return byType(income).entrySet()
			.stream()
			.map((entry) -> new SourceIncome(IncomeSource.valueOf(entry.getKey()), entry.getValue()))
			.sorted(Comparator.comparing(SourceIncome::amountLkr, Comparator.reverseOrder())
				.thenComparing(SourceIncome::source))
			.toList();
	}

	private static Map<String, BigDecimal> byType(List<EntryTotal> entries) {
		return entries.stream()
			.collect(Collectors.groupingBy(EntryTotal::type,
					Collectors.reducing(BigDecimal.ZERO, EntryTotal::amountLkr, BigDecimal::add)));
	}

	private static List<CropMoney> byCrop(List<EntryTotal> all, Map<Long, CycleCostsResponse> mine) {
		// groupingBy refuses null, which is income without a crop
		Map<Long, List<EntryTotal>> byCycle = all.stream()
			.filter((entry) -> entry.cropCycleId() != null)
			.collect(Collectors.groupingBy(EntryTotal::cropCycleId));
		List<EntryTotal> withoutCrop = all.stream().filter((entry) -> entry.cropCycleId() == null).toList();
		List<CropMoney> rows = byCycle.entrySet()
			.stream()
			.map((entry) -> toCrop(mine.get(entry.getKey()), entry.getValue()))
			.collect(Collectors.toList());
		if (!withoutCrop.isEmpty()) {
			rows.add(toCrop(null, withoutCrop));
		}
		return rows.stream().sorted(NEWEST_FIRST).toList();
	}

	/**
	 * The cycle is null for income without a crop.
	 */
	private static CropMoney toCrop(CycleCostsResponse cycle, List<EntryTotal> entries) {
		List<EntryTotal> costs = only(Kind.COST, entries);
		List<EntryTotal> income = only(Kind.INCOME, entries);
		BigDecimal result = result(costs, income);
		if (cycle == null) {
			return new CropMoney(null, null, null, false, null, sum(costs), sum(income), result);
		}
		return new CropMoney(cycle.cropCycleId(), cycle.crop(), cycle.plotName(), cycle.plotRemoved(),
				cycle.plantingDate(), sum(costs), sum(income), result);
	}

	private static List<EntryTotal> only(Kind kind, Collection<EntryTotal> entries) {
		return entries.stream().filter((entry) -> entry.kind() == kind).toList();
	}

	private static BigDecimal sum(List<EntryTotal> entries) {
		return entries.stream().map(EntryTotal::amountLkr).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static int count(List<EntryTotal> entries) {
		return entries.stream().mapToInt(EntryTotal::entries).sum();
	}

	/**
	 * Null with one side missing, or it would look like a real profit or loss (ATC-028).
	 */
	private static BigDecimal result(List<EntryTotal> costs, List<EntryTotal> income) {
		return (costs.isEmpty() || income.isEmpty()) ? null : sum(income).subtract(sum(costs));
	}

}
