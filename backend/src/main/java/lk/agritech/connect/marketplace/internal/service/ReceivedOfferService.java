package lk.agritech.connect.marketplace.internal.service;

import java.util.List;
import java.util.Set;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.marketplace.events.OfferRejected;
import lk.agritech.connect.marketplace.internal.domain.OfferStatus;
import lk.agritech.connect.marketplace.internal.repository.ListingPhotoQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.OfferRow;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.ReceivedOffer;
import lk.agritech.connect.marketplace.internal.web.dto.AnsweredOfferResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ReceivedOfferResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ReceivedOffersResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The offers a farmer received on a listing (ATC-065, ATC-066). */
@Service
public class ReceivedOfferService {

	private final ListingQueries listings;

	private final ListingPhotoQueries photos;

	private final OfferQueries offers;

	private final AccountsApi accounts;

	private final ApplicationEventPublisher events;

	private final MarketplaceAuditTrail audit;

	ReceivedOfferService(ListingQueries listings, ListingPhotoQueries photos, OfferQueries offers, AccountsApi accounts,
			ApplicationEventPublisher events, MarketplaceAuditTrail audit) {
		this.photos = photos;
		this.listings = listings;
		this.offers = offers;
		this.accounts = accounts;
		this.events = events;
		this.audit = audit;
	}

	/**
	 * The farmer's listing with its open offers, the highest total first.
	 * @throws NotFoundException when the listing is not this farmer's (404)
	 */
	@Transactional(readOnly = true)
	public ReceivedOffersResponse findOpen(long listingId, long farmerId) {
		ListingResponse listing = this.listings.find(listingId, farmerId)
			.map((row) -> ListingService.toResponse(row, this.photos.find(listingId)))
			.orElseThrow(() -> new NotFoundException("Listing"));
		List<ReceivedOffer> open = this.offers.findReceived(listingId);
		// The farmer learns only whether a buyer is verified, never who it is (ATC-091)
		Set<Long> verified = this.accounts.findVerified(open.stream().map(ReceivedOffer::buyerId).toList(), "BUYER");
		return new ReceivedOffersResponse(listing,
				open.stream().map((offer) -> toResponse(offer, verified.contains(offer.buyerId()))).toList());
	}

	/**
	 * Rejects an open offer, and tells the other modules. It works also when the listing
	 * is not for sale now. To accept an offer, see {@link AcceptOfferService}.
	 * @param revisionNo the version of the offer that the farmer looked at
	 * @throws NotFoundException when the offer is not on this farmer's listing (404)
	 * @throws ApiException when the offer is not open any more, or the buyer changed it
	 * after the farmer looked at it (409)
	 */
	@Transactional
	public AnsweredOfferResponse reject(long offerId, long farmerId, int revisionNo) {
		OfferRow offer = this.offers.lockOnListingOf(farmerId, offerId)
			.orElseThrow(() -> new NotFoundException("Offer"));
		checkCanAnswer(offer, revisionNo);
		this.offers.answer(offerId, OfferStatus.REJECTED);
		this.audit.offerRejected(offer);
		this.events.publishEvent(new OfferRejected(offerId, offer.listingId(), farmerId, offer.buyerId()));
		return new AnsweredOfferResponse(offerId, OfferStatus.REJECTED, null);
	}

	/** The offer must be locked, or it can change right after this. */
	static void checkCanAnswer(OfferRow offer, int revisionNo) {
		if (!offer.open()) {
			throw new ApiException(ErrorCode.OFFER_CLOSED,
					"This offer is not open any more, so it cannot be accepted or rejected.");
		}
		if (offer.revisionNo() != revisionNo) {
			throw new ApiException(ErrorCode.OFFER_CHANGED,
					"The buyer changed this offer in the meantime. Look at it again, then answer.");
		}
	}

	private static ReceivedOfferResponse toResponse(ReceivedOffer offer, boolean buyerVerified) {
		return new ReceivedOfferResponse(offer.id(), offer.number(), offer.pricePerUnit(), offer.quantity(),
				offer.totalValue(), offer.expiresAt(), offer.notes(), offer.revisionNo(), buyerVerified);
	}

}
