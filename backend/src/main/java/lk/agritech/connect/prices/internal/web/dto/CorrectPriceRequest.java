package lk.agritech.connect.prices.internal.web.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The corrected values of a saved reference price (ATC-051). Only the unit and the prices
 * can be corrected: the crop, variety, market, price type, source and report date are
 * what the price is, so a mistake there is a different price.
 *
 * @param unit a unit code such as {@code KG}, or its English name
 * @param priceMin lowest price in rupees, or empty
 * @param priceMax highest price in rupees, or empty
 * @param priceAvg average price in rupees, or empty
 * @param reason why the price is corrected, kept in the audit history
 */
public record CorrectPriceRequest(
		@NotBlank(message = "Choose a unit.") @Size(max = CreatePriceRequest.NAME_MAX,
				message = CreatePriceRequest.LONG_NAME) String unit,
		@Schema(nullable = true) BigDecimal priceMin, @Schema(nullable = true) BigDecimal priceMax,
		@Schema(nullable = true) BigDecimal priceAvg,
		@NotBlank(message = "Say why the price is corrected.") @Size(max = 300,
				message = "Keep the reason under 300 characters.") String reason) {

}
