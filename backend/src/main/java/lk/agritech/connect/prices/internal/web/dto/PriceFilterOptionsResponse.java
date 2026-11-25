package lk.agritech.connect.prices.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What the price filters can offer (ATC-048): only crops and markets that have at least
 * one reference price, so choosing one never gives an empty list.
 */
@Schema(description = "Crops and markets that have reference prices, for the price filters.")
public record PriceFilterOptionsResponse(
		@Schema(description = "Crops with prices, by English name.") List<MarketPriceResponse.Crop> crops,
		@Schema(description = "Markets with prices, by name.") List<MarketPriceResponse.Market> markets) {

}
