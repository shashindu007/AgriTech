package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * An open offer as the farmer sees it (ATC-065). It never says who the buyer is: names
 * and contact details are hidden by default.
 */
@Schema(description = "A buyer's open offer on my listing. It is not a reference price and not a sale.")
public record ReceivedOfferResponse(long id,
		@Schema(description = "1 for the first offer on the listing. It stays the same when others close.") int number,
		@Schema(description = "In rupees, for one unit of the listing.") BigDecimal pricePerUnit,
		@Schema(description = "In the unit of the listing.") BigDecimal quantity,
		@Schema(description = "Price × quantity in rupees, calculated by the server.") BigDecimal totalValue,
		@Schema(description = "The end of the last day in Sri Lanka.") Instant expiresAt,
		@Schema(nullable = true) String notes,
		@Schema(description = "Send it back with the answer to the offer.") int revisionNo,
		@Schema(description = "Whether an administrator has verified this buyer (ATC-091).") boolean buyerVerified) {

}
