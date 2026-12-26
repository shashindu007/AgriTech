package lk.agritech.connect.marketplace;

import java.util.Collection;
import java.util.Map;

/**
 * Hiding listings, for the administrator screens (ATC-092, ATC-093). These <strong>do not
 * check who is asking</strong>, so the endpoint that calls them must be for
 * administrators only.
 */
public interface ListingModerationApi {

	/** These listings by ID, in every status. An unknown ID is left out. */
	Map<Long, ModeratedListing> findListings(Collection<Long> listingIds);

	/** In how many orders that are not finished this user sells or buys. */
	long countOpenOrders(long userId);

	/**
	 * Takes a listing off the market. Its farmer cannot publish it again. Offers stay as
	 * they are, but nobody can accept them while the listing is hidden.
	 * @param reason 1 to 500 characters, for the audit history
	 * @throws lk.agritech.connect.shared.error.NotFoundException when there is no such
	 * listing (404)
	 * @throws lk.agritech.connect.shared.error.ConflictException when it is neither
	 * active nor paused (409)
	 */
	void hide(long listingId, long adminId, String reason);

	/**
	 * Ends the hiding. The listing is paused then, so its farmer decides when it is for
	 * sale again.
	 * @throws lk.agritech.connect.shared.error.NotFoundException when there is no such
	 * listing (404)
	 * @throws lk.agritech.connect.shared.error.ConflictException when it is not hidden
	 * (409)
	 */
	void showAgain(long listingId, long adminId, String reason);

}
