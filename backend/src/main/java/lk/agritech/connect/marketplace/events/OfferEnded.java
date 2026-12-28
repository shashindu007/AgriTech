package lk.agritech.connect.marketplace.events;

/**
 * An open offer ended without an answer of the farmer, because the listing is not for
 * sale any more (ATC-092, ATC-093). It is published inside the transaction that saves
 * this.
 *
 * @param buyerId who should hear about it
 */
public record OfferEnded(long offerId, long listingId, long buyerId) {

}
