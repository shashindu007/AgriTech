package lk.agritech.connect.finance.internal.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;

import lk.agritech.connect.finance.internal.domain.CostCategory;
import lk.agritech.connect.finance.internal.repository.CycleSummaryQueries.SummaryRow;
import lk.agritech.connect.finance.internal.web.dto.CategoryCost;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** How the kinds of cost of one crop are shown (ATC-026). */
class CostSummaryServiceTests {

	@Test
	void leavesOutKindsWithNothingSpentAndPutsTheLargestFirst() {
		SummaryRow row = row(Map.of(CostCategory.SEED, "200", CostCategory.LABOUR, "1500.75", CostCategory.WATER, "0"));

		assertThat(CostSummaryService.categories(row)).containsExactly(
				new CategoryCost(CostCategory.LABOUR, new BigDecimal("1500.75")),
				new CategoryCost(CostCategory.SEED, new BigDecimal("200")));
	}

	@Test
	void theSameAmountKeepsTheOrderOfTheList() {
		SummaryRow row = row(
				Map.of(CostCategory.OTHER, "100", CostCategory.SEED, "100.00", CostCategory.TRANSPORT, "100"));

		assertThat(CostSummaryService.categories(row)).extracting(CategoryCost::category)
			.containsExactly(CostCategory.SEED, CostCategory.TRANSPORT, CostCategory.OTHER);
	}

	@Test
	void aCropWithoutCostsHasNoKinds() {
		assertThat(CostSummaryService.categories(row(Map.of()))).isEmpty();
	}

	private static SummaryRow row(Map<CostCategory, String> amounts) {
		Map<CostCategory, BigDecimal> byCategory = new EnumMap<>(CostCategory.class);
		for (CostCategory category : CostCategory.values()) {
			byCategory.put(category, new BigDecimal(amounts.getOrDefault(category, "0")));
		}
		return new SummaryRow(1, 2, 3, "ACTIVE", LocalDate.of(2026, 12, 1), amounts.size(), BigDecimal.ZERO, byCategory,
				null, null, 0, BigDecimal.ZERO, null);
	}

}
