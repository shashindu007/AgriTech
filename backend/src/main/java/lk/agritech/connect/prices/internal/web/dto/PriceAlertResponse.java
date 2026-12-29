package lk.agritech.connect.prices.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.prices.internal.domain.AlertDirection;
import lk.agritech.connect.prices.internal.domain.PriceType;

/** One of the farmer's price alerts (ATC-052), with the names the screen shows. */
@Schema(description = "One of my price alerts. It compares reference prices, which are not offers.")
public record PriceAlertResponse(long id, MarketPriceResponse.Crop crop,
		@Schema(nullable = true, description = "Empty for any market.") MarketPriceResponse.Market market,
		PriceType priceType, MarketPriceResponse.Unit unit, AlertDirection direction, BigDecimal targetPriceLkr,
		@Schema(description = "False after it was reached. It stays off until the farmer switches it on again.") boolean active,
		@Schema(nullable = true,
				description = "When a report reached it the last time. Empty when that never happened.") Instant reachedAt) {

}
