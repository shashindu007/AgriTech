package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.marketplace.internal.domain.OfferStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** A buyer's own offer (ATC-063). */
@Schema(description = "An offer to buy produce. It is not a reference price and not a sale.")
public record OfferResponse(long id, long listingId, @Schema(description = "In rupees.") BigDecimal pricePerUnit,
		BigDecimal quantity, TranslatedNames unit,
		@Schema(description = "Price × quantity in rupees, calculated by the server.") BigDecimal totalValue,
		@Schema(description = "The end of the last day in Sri Lanka.") Instant expiresAt,
		@Schema(nullable = true) String notes, OfferStatus status,
		@Schema(description = "Send it back with a change.") int revisionNo) {

}
