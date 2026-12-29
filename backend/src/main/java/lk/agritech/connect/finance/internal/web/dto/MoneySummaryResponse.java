package lk.agritech.connect.finance.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A farmer's costs and income of the chosen days (ATC-030), to read or print. Worked out
 * from the saved records each time, so it is never out of date.
 */
@Schema(description = "My costs and income of the chosen days, from the records I saved.")
public record MoneySummaryResponse(LocalDate from, LocalDate to,
		@Schema(description = "All costs together, in rupees.") BigDecimal costTotalLkr,
		@Schema(description = "How many costs were saved.") int costCount,
		@Schema(description = "Only the kinds with money spent, the largest first.") List<CategoryCost> costs,
		@Schema(description = "All income together, in rupees.") BigDecimal incomeTotalLkr,
		@Schema(description = "How many times income was saved.") int incomeCount,
		@Schema(description = "Only the sources with money received, the largest first.") List<SourceIncome> income,
		@Schema(nullable = true,
				description = "An estimate: income minus costs, in rupees; below 0 is a loss. Null when no cost or no income is saved for these days.") BigDecimal resultLkr,
		@Schema(description = "One row for each crop with money spent or received, the newest planting first; income without a crop is last.") List<CropMoney> crops) {

}
