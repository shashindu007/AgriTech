package lk.agritech.connect.marketplace.events;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The farmer and the buyer agreed on the final quantity, and the sale is done (ATC-071).
 * It is published once for an order, inside the transaction that saves this.
 *
 * @param completedBy the farmer or the buyer who confirmed; the other one should hear
 * about it
 * @param harvestId the harvest that was sold, or null for planned produce
 * @param cropCycleId the crop cycle of planned produce, or null for a harvest
 * @param totalAmount the final amount in rupees
 */
public record OrderCompleted(long orderId, long listingId, long farmerId, long buyerId, long completedBy,
		Long harvestId, Long cropCycleId, BigDecimal totalAmount, Instant completedAt) {

}
