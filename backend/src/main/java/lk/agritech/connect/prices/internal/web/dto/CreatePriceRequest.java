package lk.agritech.connect.prices.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.prices.internal.domain.PriceType;

/**
 * One reference price an admin types into the form (ATC-051). The fields are the same as
 * the columns of a price file, and go through the same checks.
 *
 * @param sourceCode where the report comes from, for example {@code HARTI}
 * @param reportDate the date of the report, not in the future
 * @param crop the English crop name from the crop list
 * @param variety a variety of the crop, or empty
 * @param market the market name from the market list
 * @param unit a unit code such as {@code KG}, or its English name
 * @param priceMin lowest price in rupees, or empty
 * @param priceMax highest price in rupees, or empty
 * @param priceAvg average price in rupees, or empty
 */
public record CreatePriceRequest(
		@NotBlank(message = "Choose a price source.") @Size(max = NAME_MAX, message = LONG_NAME) String sourceCode,
		@NotNull(message = "Enter the report date.") LocalDate reportDate,
		@NotBlank(message = "Choose a crop.") @Size(max = NAME_MAX, message = LONG_NAME) String crop,
		@Schema(nullable = true) @Size(max = NAME_MAX, message = LONG_NAME) String variety,
		@NotBlank(message = "Choose a market.") @Size(max = NAME_MAX, message = LONG_NAME) String market,
		@NotNull(message = "Choose a price type.") PriceType priceType,
		@NotBlank(message = "Choose a unit.") @Size(max = NAME_MAX, message = LONG_NAME) String unit,
		@Schema(nullable = true) BigDecimal priceMin, @Schema(nullable = true) BigDecimal priceMax,
		@Schema(nullable = true) BigDecimal priceAvg) {

	/** The longest name in our lists. */
	public static final int NAME_MAX = 150;

	public static final String LONG_NAME = "Use at most 150 characters.";

}
