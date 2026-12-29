package lk.agritech.connect.finance.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * What a crop cost so far (ATC-026): the total and how it splits into kinds of cost, and
 * the income saved for it (ATC-027), and the estimated result (ATC-028). The expected and
 * actual harvest are next to them (ATC-029). Worked out from the saved records each time,
 * so it is never out of date.
 */
@Schema(description = "What a crop cost so far, split into kinds of cost, the income saved for it and the estimated result.")
public record CycleCostsResponse(long cropCycleId, TranslatedNames crop, long plotId, String plotName,
		@Schema(description = "True when the farmer removed the plot since.") boolean plotRemoved,
		@Schema(allowableValues = {
				"ACTIVE", "COMPLETED", "ABANDONED" }) String status,
		LocalDate plantingDate,
		@Schema(description = "All costs together, in rupees. 0 when there is none yet.") BigDecimal totalLkr,
		@Schema(description = "How many costs were saved.") int expenseCount,
		@Schema(description = "Only the kinds with money spent, the largest first.") List<CategoryCost> categories,
		@Schema(nullable = true,
				description = "The date of the first cost; null when there is none.") LocalDate firstExpenseDate,
		@Schema(nullable = true,
				description = "The date of the latest cost; null when there is none.") LocalDate lastExpenseDate,
		@Schema(description = "All income saved for this crop, in rupees. 0 when there is none yet.") BigDecimal incomeTotalLkr,
		@Schema(description = "How many times income was saved.") int incomeCount,
		@Schema(nullable = true,
				description = "An estimate: saved income minus saved costs, in rupees; below 0 is a loss. Null when no cost or no income is saved, because the result is not known.") BigDecimal resultLkr,
		HarvestComparisonResponse harvest){

}
