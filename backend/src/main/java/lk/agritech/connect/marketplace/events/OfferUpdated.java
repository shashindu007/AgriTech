package lk.agritech.connect.marketplace.events;

/**
 * A buyer changed an open offer (ATC-064). It is published inside the transaction that
 * saves the change.
 *
 * @param farmerId the owner of the listing, who should hear about it
 */
public record OfferUpdated(long offerId, long listingId, long farmerId, long buyerId) {

}
