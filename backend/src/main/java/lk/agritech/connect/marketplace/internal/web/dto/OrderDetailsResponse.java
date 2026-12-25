package lk.agritech.connect.marketplace.internal.web.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.marketplace.internal.domain.OrderSide;
import lk.agritech.connect.marketplace.internal.domain.OrderStatus;

/**
 * An order with everything that happened to it, the oldest first (ATC-070).
 */
public record OrderDetailsResponse(OrderResponse order, List<OrderHistoryEntry> history) {

	/** One step. The same status twice means that the farmer suggested another date. */
	public record OrderHistoryEntry(OrderStatus status,
			@Schema(nullable = true,
					description = "Empty when it was neither the farmer nor the buyer.") OrderSide changedBy,
			Instant changedAt, @Schema(nullable = true) String note) {

	}

}
