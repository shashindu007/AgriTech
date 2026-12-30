package lk.agritech.connect.inputshop.internal.web.dto;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.inputshop.internal.domain.ProductStatus;
import lk.agritech.connect.inputshop.internal.domain.StockStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** One of the dealer's own products (ATC-078). */
@Schema(description = "One of my products.")
public record ProductResponse(long id, int categoryId, TranslatedNames category, String name,
		@Schema(nullable = true) String brand, String description,
		@Schema(description = "How much is in one package.") BigDecimal packageSize, short packageUnitId,
		TranslatedNames packageUnit, @Schema(description = "Rupees for one package.") BigDecimal priceLkr,
		@Schema(description = "Packages in stock.") int stockQty, StockStatus stockStatus,
		@Schema(description = "Farmers see only ACTIVE products.") ProductStatus status,
		@Schema(description = "Send it back with a change. An older version is refused (409).") int version,
		@Schema(description = "My photos of this product, the first one shown first.") List<Long> photoIds) {

}
