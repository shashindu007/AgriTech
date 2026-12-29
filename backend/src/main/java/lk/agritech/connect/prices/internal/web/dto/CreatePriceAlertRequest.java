package lk.agritech.connect.prices.internal.web.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lk.agritech.connect.prices.internal.domain.AlertDirection;
import lk.agritech.connect.prices.internal.domain.PriceType;

/**
 * A new price alert (ATC-052).
 *
 * @param marketId empty for any market
 * @param unitId only prices in this unit are compared, for example kilogram
 * @param targetPriceLkr in rupees for one unit
 */
public record CreatePriceAlertRequest(@NotNull(message = "Choose a crop.") Integer cropId,
		@Schema(nullable = true, description = "Empty for any market.") Integer marketId,
		@NotNull(message = "Choose a price type.") PriceType priceType,
		@NotNull(message = "Choose a unit.") Short unitId,
		@NotNull(message = ChangePriceAlertRequest.NO_DIRECTION) AlertDirection direction,
		@NotNull(message = ChangePriceAlertRequest.NO_PRICE) @DecimalMin(value = "0", inclusive = false,
				message = ChangePriceAlertRequest.BAD_PRICE) @Digits(integer = 10, fraction = 2,
						message = ChangePriceAlertRequest.BAD_PRICE) BigDecimal targetPriceLkr) {

}
