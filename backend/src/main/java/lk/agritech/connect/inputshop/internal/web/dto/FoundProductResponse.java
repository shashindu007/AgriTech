package lk.agritech.connect.inputshop.internal.web.dto;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.inputshop.internal.domain.StockStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A product as farmers see it in the search (ATC-080). The number of packages in stock is
 * only for the dealer.
 */
@Schema(description = "An approved product of a verified dealer.")
public record FoundProductResponse(long id, TranslatedNames category, String name,
		@Schema(nullable = true) String brand, String description,
		@Schema(description = "How much is in one package.") BigDecimal packageSize, TranslatedNames packageUnit,
		@Schema(description = "Rupees for one package.") BigDecimal priceLkr, StockStatus stockStatus,
		@Schema(description = "The crops an administrator checked. Empty: nothing was checked, "
				+ "so do not say anything about crops.") List<TranslatedNames> suitableCrops,
		@Schema(nullable = true, description = "Link to the first photo. It works for a few minutes.") String photoUrl,
		ProductDealer dealer) {

	/** The verified dealer who sells it. */
	@Schema(description = "Who sells the product.")
	public record ProductDealer(@Schema(description = "The ID of the shop.") long id, String businessName,
			TranslatedNames district,
			@Schema(description = "Whether the dealer has a shop page that can be opened.") boolean hasShop) {

	}

}
