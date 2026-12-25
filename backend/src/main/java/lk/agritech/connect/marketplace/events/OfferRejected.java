package lk.agritech.connect.marketplace.events;

/**
 * A farmer rejected an open offer (ATC-066). It is published inside the transaction that
 * saves this.
 *
 * @param buyerId the buyer, who should hear about it
 */
public record OfferRejected(long offerId, long listingId, long farmerId, long buyerId) {

}
