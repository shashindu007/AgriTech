package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * One side enters the final quantity of an order, or the other side confirms the one they
 * see (ATC-071).
 *
 * @param finalQuantity in the unit of the order
 */
public record FinalQuantityRequest(
		@NotNull(message = "Enter the final quantity.") @Positive(message = CreateListingRequest.BAD_QUANTITY) @Digits(
				integer = 9, fraction = 3, message = CreateListingRequest.BAD_QUANTITY) BigDecimal finalQuantity) {

}
