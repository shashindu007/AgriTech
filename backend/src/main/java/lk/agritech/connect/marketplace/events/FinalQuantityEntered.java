package lk.agritech.connect.marketplace.events;

import java.time.Instant;

/**
 * The farmer or the buyer entered how much was really handed over, or corrected it
 * (ATC-071). The sale is not done yet: the other side has to confirm the quantity. It is
 * published inside the transaction that saves this.
 *
 * @param enteredBy the farmer or the buyer; the other one should hear about it
 * @param enteredAt tells two corrections apart
 */
public record FinalQuantityEntered(long orderId, long listingId, long farmerId, long buyerId, long enteredBy,
		Instant enteredAt) {

}
