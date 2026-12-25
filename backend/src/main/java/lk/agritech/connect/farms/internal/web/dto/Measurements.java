package lk.agritech.connect.farms.internal.web.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.farms.internal.domain.LengthUnit;

/**
 * The length and width of a plot (ATC-012). The server calculates the area from them.
 *
 * @param length above 0, at most 10,000, at most 3 decimals
 * @param width above 0, at most 10,000, at most 3 decimals
 * @param unit the unit of both
 */
public record Measurements(
		@NotNull(message = NEEDED) @Positive(message = NEEDED) @DecimalMax(value = "10000",
				message = TOO_LARGE) @Digits(integer = 5, fraction = 3, message = DECIMALS) BigDecimal length,
		@NotNull(message = NEEDED) @Positive(message = NEEDED) @DecimalMax(value = "10000",
				message = TOO_LARGE) @Digits(integer = 5, fraction = 3, message = DECIMALS) BigDecimal width,
		@NotNull(message = "Choose metres or feet.") LengthUnit unit) {

	static final String NEEDED = "Enter a number above 0.";

	static final String TOO_LARGE = "Enter a number up to 10,000.";

	static final String DECIMALS = "Use at most 3 decimals.";

}
