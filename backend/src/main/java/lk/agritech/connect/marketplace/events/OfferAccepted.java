package lk.agritech.connect.marketplace.events;

/**
 * A farmer accepted an offer, and there is an order now (ATC-066). It is published inside
 * the transaction that saves this.
 *
 * @param buyerId the buyer, who should hear about it
 */
public record OfferAccepted(long offerId, long listingId, long farmerId, long buyerId, long orderId) {

}
