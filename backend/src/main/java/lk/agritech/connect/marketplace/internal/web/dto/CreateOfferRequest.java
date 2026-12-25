package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * A buyer's new offer on a listing (ATC-063). The total is never sent: the server
 * calculates it.
 *
 * @param pricePerUnit rupees for one unit of the listing
 * @param quantity how much the buyer wants, in the unit of the listing
 * @param lastDay the offer is open until the end of this day in Sri Lanka
 * @param notes free text for the farmer, or empty
 */
public record CreateOfferRequest(
		@NotNull(message = "Enter your price.") @Positive(message = BAD_PRICE) @Digits(integer = 10, fraction = 2,
				message = BAD_PRICE) BigDecimal pricePerUnit,
		@NotNull(message = "Enter the quantity.") @Positive(message = CreateListingRequest.BAD_QUANTITY) @Digits(
				integer = 9, fraction = 3, message = CreateListingRequest.BAD_QUANTITY) BigDecimal quantity,
		@NotNull(message = "Enter the last day of your offer.") LocalDate lastDay,
		@Schema(nullable = true) @Size(max = 500, message = LONG_NOTES) @Pattern(regexp = NOTES,
				message = BAD_NOTES) String notes) {

	static final String BAD_PRICE = "Enter a price above 0, with up to 2 decimals.";

	static final String LONG_NOTES = "Keep the notes to 500 characters or fewer.";

	static final String NOTES = "[^\\x00]*";

	static final String BAD_NOTES = "Remove special control characters from the text.";

	public CreateOfferRequest {
		notes = (notes != null && !notes.isBlank()) ? notes.strip() : null;
	}

}
