package lk.agritech.connect.prices.internal.web.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lk.agritech.connect.prices.internal.domain.AlertDirection;

/**
 * A new target for a saved price alert (ATC-052). Another crop, market, price type or
 * unit is a new alert.
 *
 * @param targetPriceLkr in rupees for one unit
 */
public record ChangePriceAlertRequest(@NotNull(message = NO_DIRECTION) AlertDirection direction,
		@NotNull(message = NO_PRICE) @DecimalMin(value = "0", inclusive = false, message = BAD_PRICE) @Digits(
				integer = 10, fraction = 2, message = BAD_PRICE) BigDecimal targetPriceLkr) {

	static final String NO_DIRECTION = "Choose 'or more' or 'or less'.";

	static final String NO_PRICE = "Enter the price you wait for.";

	static final String BAD_PRICE = "Enter a price above 0 with at most 2 decimals.";

}
