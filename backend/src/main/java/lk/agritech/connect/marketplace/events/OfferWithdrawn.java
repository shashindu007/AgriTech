package lk.agritech.connect.marketplace.events;

/**
 * A buyer took back an open offer (ATC-064), so the farmer cannot accept it any more. It
 * is published inside the transaction that saves this.
 *
 * @param farmerId the owner of the listing, who should hear about it
 */
public record OfferWithdrawn(long offerId, long listingId, long farmerId, long buyerId) {

}
