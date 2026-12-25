package lk.agritech.connect.marketplace.internal.service;

import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.ReceivedOffer;
import lk.agritech.connect.marketplace.internal.web.dto.ListingResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ReceivedOfferResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ReceivedOffersResponse;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The offers a farmer received on a listing (ATC-065). */
@Service
public class ReceivedOfferService {

	private final ListingQueries listings;

	private final OfferQueries offers;

	ReceivedOfferService(ListingQueries listings, OfferQueries offers) {
		this.listings = listings;
		this.offers = offers;
	}

	/**
	 * The farmer's listing with its open offers, the highest total first.
	 * @throws NotFoundException when the listing is not this farmer's (404)
	 */
	@Transactional(readOnly = true)
	public ReceivedOffersResponse findOpen(long listingId, long farmerId) {
		ListingResponse listing = this.listings.find(listingId, farmerId)
			.map(ListingService::toResponse)
			.orElseThrow(() -> new NotFoundException("Listing"));
		return new ReceivedOffersResponse(listing,
				this.offers.findReceived(listingId).stream().map(ReceivedOfferService::toResponse).toList());
	}

	private static ReceivedOfferResponse toResponse(ReceivedOffer offer) {
		return new ReceivedOfferResponse(offer.id(), offer.number(), offer.pricePerUnit(), offer.quantity(),
				offer.totalValue(), offer.expiresAt(), offer.notes());
	}

}
