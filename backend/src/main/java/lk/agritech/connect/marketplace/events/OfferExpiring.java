package lk.agritech.connect.marketplace.events;

import java.time.Instant;

/**
 * An open offer ends today (ATC-067). It is sent once, in the morning of the last day.
 *
 * @param farmerId the owner of the listing, who can still answer
 * @param buyerId the buyer, who can still choose a later last day
 * @param expiresAt the end of the last day in Sri Lanka
 */
public record OfferExpiring(long offerId, long listingId, long farmerId, long buyerId, Instant expiresAt) {

}
