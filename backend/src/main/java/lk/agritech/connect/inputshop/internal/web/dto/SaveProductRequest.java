package lk.agritech.connect.inputshop.internal.web.dto;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.inputshop.internal.domain.StockStatus;

/**
 * What a dealer writes about a product (ATC-078), the same for a new and a changed one.
 *
 * @param categoryId one of the permitted categories
 * @param brand optional
 * @param packageSize how much is in one package
 * @param packageUnitId a unit of weight, volume or count
 * @param priceLkr rupees for one package
 * @param stockQty packages in stock; 0 only with {@code OUT}
 * @param photoIds the full list, at most 3; left out means no photos
 * @param version only for a change: the version the dealer was looking at
 */
public record SaveProductRequest(@NotNull(message = "Choose a category.") Integer categoryId,
		@NotBlank(message = "Enter the name of the product.") @Size(max = 120,
				message = "Use at most 120 characters.") String name,
		@Schema(nullable = true) @Size(max = 80, message = "Use at most 80 characters.") String brand,
		@NotBlank(message = "Write a few words about the product.") @Size(max = 2000,
				message = "Use at most 2000 characters.") String description,
		@NotNull(message = "Enter the package size.") @Positive(message = BAD_SIZE) @Digits(integer = 9, fraction = 3,
				message = BAD_SIZE) BigDecimal packageSize,
		@NotNull(message = "Choose the unit of the package.") Short packageUnitId,
		@NotNull(message = "Enter the price.") @Positive(message = BAD_PRICE) @Digits(integer = 10, fraction = 2,
				message = BAD_PRICE) BigDecimal priceLkr,
		@NotNull(message = "Enter how many packages you have.") @PositiveOrZero(message = BAD_STOCK) @Max(
				value = MAX_STOCK, message = BAD_STOCK) Integer stockQty,
		@NotNull(message = "Choose the stock status.") StockStatus stockStatus,
		@Schema(nullable = true, description = "Up to 3 of my PRODUCT_PHOTO files, the first one shown first.") @Size(
				max = 3,
				message = "Add at most 3 photos.") List<@NotNull(
						message = "Send the IDs of the photos.") Long> photoIds,
		@Schema(nullable = true, description = "Only for a change: the version you were looking at.") Integer version) {

	private static final String BAD_SIZE = "Enter a number above 0, with up to 3 decimals.";

	private static final String BAD_PRICE = "Enter an amount above 0, with up to 2 decimals.";

	private static final int MAX_STOCK = 1_000_000;

	private static final String BAD_STOCK = "Enter a whole number from 0 to 1,000,000.";

	public SaveProductRequest {
		name = (name != null) ? name.strip() : null;
		brand = (brand == null || brand.isBlank()) ? null : brand.strip();
		description = (description != null) ? description.strip() : null;
	}

	/** The photos; an empty list when none were sent. */
	public List<Long> photos() {
		return (this.photoIds != null) ? this.photoIds : List.of();
	}

}
