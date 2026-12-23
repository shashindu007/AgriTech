package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;

/**
 * A new produce listing (ATC-054). The crop, variety, grade and district are never sent:
 * the server takes them from the farmer's own records.
 *
 * @param listingKind from a recorded harvest, or planned
 * @param harvestId only for a recorded harvest
 * @param cropCycleId only for planned produce
 * @param quantity how much is listed; a harvest is listed in its own unit
 * @param unitId only for planned produce: a weight unit, or pieces
 * @param readyDate only for planned produce: today or later
 */
public record CreateListingRequest(
		@NotNull(message = "Choose a recorded harvest or an expected harvest.") ListingKind listingKind,
		@Schema(nullable = true) Long harvestId, @Schema(nullable = true) Long cropCycleId,
		@NotNull(message = "Enter the quantity.") @Positive(message = BAD_QUANTITY) @Digits(integer = 9, fraction = 3,
				message = BAD_QUANTITY) BigDecimal quantity,
		@Schema(nullable = true) Short unitId, @Schema(nullable = true) LocalDate readyDate) {

	private static final String BAD_QUANTITY = "Enter a number above 0, with up to 3 decimals.";

}
