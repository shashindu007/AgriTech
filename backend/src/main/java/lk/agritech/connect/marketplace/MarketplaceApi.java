package lk.agritech.connect.marketplace;

import java.util.Optional;

/** What other modules may ask the marketplace. */
public interface MarketplaceApi {

	/**
	 * Who sells a listing that buyers can see now (ATC-062). Buyers do not know who the
	 * farmer is, so never send this ID to the website.
	 * @return the user ID of the farmer, or empty when the listing is not active
	 */
	Optional<Long> findSellerOfActiveListing(long listingId);

}
