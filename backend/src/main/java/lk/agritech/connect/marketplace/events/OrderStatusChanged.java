package lk.agritech.connect.marketplace.events;

import java.time.Instant;

/**
 * An order went on to a new status, or the farmer suggested another collection date while
 * the buyer had not confirmed yet (ATC-070), or one side cancelled it (ATC-074). It is
 * published inside the transaction that saves this. The first status of an order comes
 * with {@link OfferAccepted}, and the completed one with {@link OrderCompleted}.
 *
 * @param changedBy the farmer or the buyer; the other one should hear about it
 * @param status the status now, for example {@code AWAITING_CONFIRMATION}
 * @param changedAt tells two changes to the same status apart
 */
public record OrderStatusChanged(long orderId, long listingId, long farmerId, long buyerId, long changedBy,
		String status, Instant changedAt) {

}
