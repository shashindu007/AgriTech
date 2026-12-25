package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.marketplace.internal.domain.OrderSide;
import lk.agritech.connect.marketplace.internal.domain.OrderStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A sale as the farmer or the buyer sees it (ATC-070, ATC-071, ATC-074). It never says
 * who the other one is: names and contact details are hidden by default.
 */
@Schema(description = "A sale that a farmer and a buyer agreed on.")
public record OrderResponse(long id, long listingId,
		@Schema(description = "Whether I sell or buy in this order.") OrderSide side, TranslatedNames crop,
		@Schema(nullable = true) TranslatedNames variety, TranslatedNames district,
		@Schema(description = "Agreed in the offer.") BigDecimal quantity, TranslatedNames unit,
		@Schema(description = "COUNT: only whole numbers.") String unitKind,
		@Schema(description = "The agreed price in rupees, for one unit.") BigDecimal unitPrice,
		@Schema(description = "In rupees. For the final quantity when the order is COMPLETED; before that, for the "
				+ "quantity of the offer.") BigDecimal totalAmount,
		@Schema(nullable = true, description = "The notes of the buyer on the offer.") String collectionTerms,
		@Schema(nullable = true,
				description = "Agreed when the status is READY_FOR_COLLECTION; before that, only suggested.") LocalDate collectionDate,
		OrderStatus status, Instant createdAt, @Schema(nullable = true) Instant completedAt,
		@Schema(description = "I can suggest a collection date now, or another one.") boolean canSuggestDate,
		@Schema(description = "I can confirm the collection date now.") boolean canConfirmDate,
		@Schema(nullable = true,
				description = "What was really handed over. Only suggested until the order is COMPLETED.") BigDecimal finalQuantity,
		@Schema(nullable = true, description = "In rupees, for the final quantity.") BigDecimal finalTotal,
		@Schema(nullable = true, description = "The side that entered the final quantity.") OrderSide finalQuantityBy,
		@Schema(description = "I can enter the final quantity now, or another one.") boolean canSuggestQuantity,
		@Schema(description = "I can confirm the final quantity of the other side now.") boolean canComplete,
		@Schema(description = "I can cancel the order now.") boolean canCancel) {

}
