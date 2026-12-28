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
import lk.agritech.connect.marketplace.internal.domain.ListingOptions;

/**
 * What a farmer may change in a listing (ATC-055, ATC-056). Everything else comes from
 * the harvest or crop it was made from.
 *
 * @param quantity the new total, in the unit of the listing
 * @param readyDate only for planned produce: today or later
 * @param askingPricePerUnit in rupees; empty removes it
 * @param minOrderQuantity not more than the quantity; empty removes it
 * @param deliveryOption empty removes it
 * @param version the version of the listing the farmer was looking at
 * @param photoIds the full new list; empty removes all, and null keeps them
 */
public record UpdateListingRequest(
		@NotNull(message = "Enter the quantity.") @Positive(message = CreateListingRequest.BAD_QUANTITY) @Digits(
				integer = 9, fraction = 3, message = CreateListingRequest.BAD_QUANTITY) BigDecimal quantity,
		@Schema(nullable = true) LocalDate readyDate,
		@Schema(nullable = true, description = "Rupees for one unit.") @Positive(
				message = CreateOfferRequest.BAD_PRICE) @Digits(integer = 10, fraction = 2,
						message = CreateOfferRequest.BAD_PRICE) BigDecimal askingPricePerUnit,
		@Schema(nullable = true, description = "The smallest quantity for an offer.") @Positive(
				message = CreateListingRequest.BAD_QUANTITY) @Digits(integer = 9, fraction = 3,
						message = CreateListingRequest.BAD_QUANTITY) BigDecimal minOrderQuantity,
		@Schema(nullable = true) DeliveryOption deliveryOption, @NotNull(message = VERSION_NEEDED) Integer version,
		@Schema(nullable = true,
				description = "The full new list of photos. Empty removes all; left out keeps them.") @Size(max = 3,
						message = "Add at most 3 photos.") List<@NotNull(
								message = "Send the IDs of the photos.") Long> photoIds) {

	static final String VERSION_NEEDED = "Send the version of the listing.";

	public ListingOptions options() {
		return new ListingOptions(this.askingPricePerUnit, this.minOrderQuantity, this.deliveryOption);
	}

}
