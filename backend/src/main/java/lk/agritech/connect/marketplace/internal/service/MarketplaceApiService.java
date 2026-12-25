package lk.agritech.connect.marketplace.internal.service;

import java.util.Optional;

import lk.agritech.connect.marketplace.MarketplaceApi;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The answers the marketplace gives other modules ({@link MarketplaceApi}). */
@Service
class MarketplaceApiService implements MarketplaceApi {

	private final ListingQueries listings;

	MarketplaceApiService(ListingQueries listings) {
		this.listings = listings;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<Long> findSellerOfActiveListing(long listingId) {
		return this.listings.findSellerOfActive(listingId);
	}

}
