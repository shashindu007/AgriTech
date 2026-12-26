package lk.agritech.connect.finance.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.finance.internal.domain.IncomeSource;

/**
 * Money a farmer received (ATC-027).
 *
 * @param source produce sale or other income
 * @param incomeDate the day it was received, not in the future
 * @param amountLkr the amount in rupees; the limits match {@code numeric(12,2)}
 * @param cropCycleId the crop it came from, or null when there is none or it is not known
 * @param description details, for example who paid, or empty
 */
public record RecordIncomeRequest(@NotNull(message = "Choose the income type.") IncomeSource source,
		@NotNull(message = "Enter the date.") LocalDate incomeDate,
		@NotNull(message = "Enter the amount in Rs.") @DecimalMin(value = "0", inclusive = false,
				message = BAD_MONEY) @Digits(integer = 10, fraction = 2, message = BAD_MONEY) BigDecimal amountLkr,
		@Schema(nullable = true) Long cropCycleId,
		@Schema(nullable = true) @Size(max = 200, message = "Keep the details to 200 characters or fewer.") @Pattern(
				regexp = "^[^\\p{Cntrl}]*$",
				message = "Remove special control characters from the text.") String description) {

	static final String BAD_MONEY = "Enter an amount in Rs above 0, with up to 2 decimals.";

	public RecordIncomeRequest {
		description = (description != null && !description.isBlank()) ? description.strip() : null;
	}

}
