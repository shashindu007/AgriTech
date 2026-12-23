package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.crops.internal.domain.ExpenseCategory;

/**
 * Money spent on a crop cycle (ATC-020).
 *
 * @param category what the cost was for
 * @param expenseDate the day it was paid, not in the future
 * @param amountLkr the cost in rupees
 * @param description details, for example the quantity and unit, or empty
 */
public record RecordExpenseRequest(@NotNull(message = "Choose the cost type.") ExpenseCategory category,
		@NotNull(message = "Enter the date.") LocalDate expenseDate,
		@NotNull(message = "Enter the amount in Rs.") BigDecimal amountLkr,
		@Schema(nullable = true) @Size(max = 200, message = "Keep the details to 200 characters or fewer.") @Pattern(
				regexp = "^[^\\p{Cntrl}]*$", message = UpdateCropCycleRequest.BAD_CHARACTER) String description) {

	public RecordExpenseRequest {
		description = (description != null && !description.isBlank()) ? description.strip() : null;
	}

}
