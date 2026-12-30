package lk.agritech.connect.inputshop.internal.web.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lk.agritech.connect.inputshop.internal.domain.StockStatus;

/**
 * The price and the stock of a product, without its other details (ATC-079). The limits
 * are the ones of {@link SaveProductRequest}.
 *
 * @param priceLkr rupees for one package
 * @param stockQty packages in stock; 0 only with {@code OUT}
 * @param version the version the dealer was looking at
 */
public record UpdateStockAndPriceRequest(
		@NotNull(message = "Enter the price.") @Positive(message = SaveProductRequest.BAD_PRICE) @Digits(integer = 10,
				fraction = 2, message = SaveProductRequest.BAD_PRICE) BigDecimal priceLkr,
		@NotNull(message = "Enter how many packages you have.") @PositiveOrZero(
				message = SaveProductRequest.BAD_STOCK) @Max(value = SaveProductRequest.MAX_STOCK,
						message = SaveProductRequest.BAD_STOCK) Integer stockQty,
		@NotNull(message = "Choose the stock status.") StockStatus stockStatus,
		@Schema(description = "The version I was looking at. An older one is refused (409).") @NotNull(
				message = "Send the version of the product.") Integer version) {

}
