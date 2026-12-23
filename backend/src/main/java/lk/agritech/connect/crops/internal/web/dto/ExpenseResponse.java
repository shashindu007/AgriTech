package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.internal.domain.ExpenseCategory;

/** Money spent on one of the farmer's crop cycles (ATC-020). */
@Schema(description = "Money spent on one of my crop cycles.")
public record ExpenseResponse(long id, ExpenseCategory category, LocalDate expenseDate,
		@Schema(description = "The cost in rupees.") BigDecimal amountLkr, @Schema(nullable = true) String description,
		@Schema(nullable = true,
				description = "The fertilizer, when the cost was saved with a fertilizer record.") String productName) {

}
