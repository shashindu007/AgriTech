package lk.agritech.connect.inputshop.internal.web.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.inputshop.internal.domain.CollectionPreference;
import lk.agritech.connect.inputshop.internal.domain.InputOrderKind;

/**
 * What a farmer sends to a dealer about one product (ATC-082).
 *
 * @param quantity packages; needed for an order
 * @param seenPriceLkr the price of one package on the farmer's screen; needed for an
 * order
 * @param collection needed for an order
 * @param message needed for an enquiry
 */
public record PlaceOrderRequest(@NotNull(message = "Choose an order or an enquiry.") InputOrderKind kind,
		@NotNull(message = "Choose a product.") Long productId,
		@Schema(nullable = true, description = "How many packages. Only for an order.") @Positive(
				message = "Enter a whole number of packages, 1 or more.") Integer quantity,
		@Schema(nullable = true,
				description = "Only for an order: the price of one package that I see. When it is "
						+ "not the price any more, nothing is ordered (409).") BigDecimal seenPriceLkr,
		@Schema(nullable = true,
				description = "Only for an order: how I would like to get it.") CollectionPreference collection,
		@Schema(nullable = true, description = "Needed for an enquiry. The dealer reads it.") @Size(max = 1000,
				message = "Use at most 1000 characters.") String message) {

	public PlaceOrderRequest {
		message = (message == null || message.isBlank()) ? null : message.strip();
	}

}
