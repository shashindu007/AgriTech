package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * What a farmer may change in a listing (ATC-056). Everything else comes from the harvest
 * or crop it was made from.
 *
 * @param quantity the new total, in the unit of the listing
 * @param readyDate only for planned produce: today or later
 * @param version the version of the listing the farmer was looking at
 */
public record UpdateListingRequest(
		@NotNull(message = "Enter the quantity.") @Positive(message = CreateListingRequest.BAD_QUANTITY) @Digits(
				integer = 9, fraction = 3, message = CreateListingRequest.BAD_QUANTITY) BigDecimal quantity,
		@Schema(nullable = true) LocalDate readyDate, @NotNull(message = VERSION_NEEDED) Integer version) {

	static final String VERSION_NEEDED = "Send the version of the listing.";

}
