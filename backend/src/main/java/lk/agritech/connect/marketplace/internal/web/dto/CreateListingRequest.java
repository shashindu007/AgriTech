package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.marketplace.internal.domain.DeliveryOption;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.domain.ListingOptions;

/**
 * A new produce listing (ATC-054, ATC-055). The crop, variety, grade and district are
 * never sent: the server takes them from the farmer's own records.
 *
 * @param listingKind from a recorded harvest, or planned
 * @param harvestId only for a recorded harvest
 * @param cropCycleId only for planned produce
 * @param quantity how much is listed; a harvest is listed in its own unit
 * @param unitId only for planned produce: a weight unit, or pieces
 * @param readyDate only for planned produce: today or later
 * @param askingPricePerUnit optional, in rupees
 * @param minOrderQuantity optional, not more than the quantity
 * @param deliveryOption optional
 * @param photoIds optional, at most 3
 */
public record CreateListingRequest(
		@NotNull(message = "Choose a recorded harvest or an expected harvest.") ListingKind listingKind,
		@Schema(nullable = true) Long harvestId, @Schema(nullable = true) Long cropCycleId,
		@NotNull(message = "Enter the quantity.") @Positive(message = BAD_QUANTITY) @Digits(integer = 9, fraction = 3,
				message = BAD_QUANTITY) BigDecimal quantity,
		@Schema(nullable = true) Short unitId, @Schema(nullable = true) LocalDate readyDate,
		@Schema(nullable = true, description = "Rupees for one unit.") @Positive(
				message = CreateOfferRequest.BAD_PRICE) @Digits(integer = 10, fraction = 2,
						message = CreateOfferRequest.BAD_PRICE) BigDecimal askingPricePerUnit,
		@Schema(nullable = true, description = "The smallest quantity for an offer.") @Positive(
				message = BAD_QUANTITY) @Digits(integer = 9, fraction = 3,
						message = BAD_QUANTITY) BigDecimal minOrderQuantity,
		@Schema(nullable = true) DeliveryOption deliveryOption,
		@Schema(nullable = true, description = "Up to 3 of my LISTING_PHOTO files, the first one shown first.") @Size(
				max = 3, message = "Add at most 3 photos.") List<@NotNull(
						message = "Send the IDs of the photos.") Long> photoIds) {

	static final String BAD_QUANTITY = "Enter a number above 0, with up to 3 decimals.";

	public ListingOptions options() {
		return new ListingOptions(this.askingPricePerUnit, this.minOrderQuantity, this.deliveryOption);
	}

}
