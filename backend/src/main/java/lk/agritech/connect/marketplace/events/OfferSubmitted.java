package lk.agritech.connect.marketplace.events;

/**
 * A buyer sent a new offer on a listing (ATC-063). It is published inside the transaction
 * that saves the offer.
 *
 * @param farmerId the owner of the listing, who should hear about it
 */
public record OfferSubmitted(long offerId, long listingId, long farmerId, long buyerId) {

}
