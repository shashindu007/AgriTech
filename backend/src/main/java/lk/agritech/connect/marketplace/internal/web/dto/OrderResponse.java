package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.marketplace.internal.domain.OrderSide;
import lk.agritech.connect.marketplace.internal.domain.OrderStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A sale as the farmer or the buyer sees it (ATC-070). It never says who the other one
 * is: names and contact details are hidden by default.
 */
@Schema(description = "A sale that a farmer and a buyer agreed on.")
public record OrderResponse(long id, long listingId,
		@Schema(description = "Whether I sell or buy in this order.") OrderSide side, TranslatedNames crop,
		@Schema(nullable = true) TranslatedNames variety, TranslatedNames district, BigDecimal quantity,
		TranslatedNames unit, @Schema(description = "The agreed price in rupees, for one unit.") BigDecimal unitPrice,
		@Schema(description = "In rupees.") BigDecimal totalAmount,
		@Schema(nullable = true, description = "The notes of the buyer on the offer.") String collectionTerms,
		@Schema(nullable = true,
				description = "Agreed when the status is READY_FOR_COLLECTION; before that, only suggested.") LocalDate collectionDate,
		OrderStatus status, Instant createdAt, @Schema(nullable = true) Instant completedAt,
		@Schema(description = "I can suggest a collection date now, or another one.") boolean canSuggestDate,
		@Schema(description = "I can confirm the collection date now.") boolean canConfirmDate) {

}
