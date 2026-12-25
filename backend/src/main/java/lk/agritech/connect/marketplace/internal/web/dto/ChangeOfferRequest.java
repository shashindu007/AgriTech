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
 * All the values of a changed offer (ATC-064), with the same rules as a new one.
 *
 * @param revisionNo the version of the offer the buyer was looking at
 * @see CreateOfferRequest
 */
public record ChangeOfferRequest(
		@NotNull(message = "Enter your price.") @Positive(message = CreateOfferRequest.BAD_PRICE) @Digits(integer = 10,
				fraction = 2, message = CreateOfferRequest.BAD_PRICE) BigDecimal pricePerUnit,
		@NotNull(message = "Enter the quantity.") @Positive(message = CreateListingRequest.BAD_QUANTITY) @Digits(
				integer = 9, fraction = 3, message = CreateListingRequest.BAD_QUANTITY) BigDecimal quantity,
		@NotNull(message = "Enter the last day of your offer.") LocalDate lastDay,
		@Schema(nullable = true) @Size(max = 500, message = CreateOfferRequest.LONG_NOTES) @Pattern(
				regexp = CreateOfferRequest.NOTES, message = CreateOfferRequest.BAD_NOTES) String notes,
		@NotNull(message = "Send the version of the offer.") Integer revisionNo) {

	/** The values without the version, to check them like a new offer. */
	public CreateOfferRequest values() {
		return new CreateOfferRequest(this.pricePerUnit, this.quantity, this.lastDay, this.notes);
	}

}
