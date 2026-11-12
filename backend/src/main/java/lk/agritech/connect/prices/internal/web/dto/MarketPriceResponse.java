package lk.agritech.connect.prices.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;

/**
 * One reference price in the price list (ATC-047). A reference price is not an offer and
 * not a live price: always show it with its source and report date.
 */
@Schema(description = "A reference price, not an offer. Always shown with its source and report date.")
public record MarketPriceResponse(long id, Crop crop,
		@Schema(description = "Empty when the report gives no variety.") String varietyName, Market market,
		PriceType priceType, Unit unit,
		@Schema(description = "Lowest price in rupees, empty when the source does not give it.") BigDecimal priceMinLkr,
		@Schema(description = "Highest price in rupees, empty when the source does not give it.") BigDecimal priceMaxLkr,
		@Schema(description = "Average price in rupees, empty when the source does not give it.") BigDecimal priceAvgLkr,
		@Schema(description = "The date of the price report.") LocalDate reportDate, Source source,
		@Schema(description = "When this price was last saved in AgriTech Connect.") Instant updatedAt) {

	/** Crop names. {@code nameSi} and {@code nameTa} are empty until translated. */
	public record Crop(int id, String nameEn, String nameSi, String nameTa) {

	}

	public record Market(int id, String name, short districtId) {

	}

	/** Unit the price is given for, for example {@code KG}: "Rs 380 per kg". */
	public record Unit(String code, String nameEn, String nameSi, String nameTa) {

	}

	/**
	 * Where the price comes from. {@code updateFrequency} is how often the source really
	 * publishes, and is empty when it is not fixed.
	 */
	public record Source(String code, String name, UpdateFrequency updateFrequency) {

	}

}
