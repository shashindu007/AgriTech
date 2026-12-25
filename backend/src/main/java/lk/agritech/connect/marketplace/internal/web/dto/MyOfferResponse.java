package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.marketplace.internal.domain.OfferStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** An offer in the buyer's own list (ATC-073). It never says who the farmer is. */
@Schema(description = "An offer to buy produce. It is not a reference price and not a sale.")
public record MyOfferResponse(long id, long listingId, TranslatedNames crop,
		@Schema(nullable = true) TranslatedNames variety, TranslatedNames district,
		@Schema(description = "In rupees.") BigDecimal pricePerUnit, BigDecimal quantity, TranslatedNames unit,
		@Schema(description = "Price × quantity in rupees, calculated by the server.") BigDecimal totalValue,
		@Schema(description = "The end of the last day in Sri Lanka.") Instant expiresAt,
		@Schema(nullable = true) String notes, OfferStatus status,
		@Schema(description = "It is open, but for less than 24 hours.") boolean endsSoon,
		@Schema(description = "Whether the page of the listing can be opened.") boolean listingForSale,
		@Schema(description = "It is closed without a sale, and I can send a new one on the "
				+ "listing.") boolean canOfferAgain) {

}
