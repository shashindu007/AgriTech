package lk.agritech.connect.marketplace.internal.service;

import lk.agritech.connect.marketplace.events.OfferAccepted;
import lk.agritech.connect.marketplace.internal.domain.OfferStatus;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.OfferRow;
import lk.agritech.connect.marketplace.internal.repository.OrderQueries;
import lk.agritech.connect.marketplace.internal.web.dto.AnsweredOfferResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Turns an offer into an order (ATC-066), so the same produce is never sold twice. */
@Service
public class AcceptOfferService {

	private final OfferQueries offers;

	private final ListingQueries listings;

	private final ListingStockService stock;

	private final OrderQueries orders;

	private final ApplicationEventPublisher events;

	private final MarketplaceAuditTrail audit;

	AcceptOfferService(OfferQueries offers, ListingQueries listings, ListingStockService stock, OrderQueries orders,
			ApplicationEventPublisher events, MarketplaceAuditTrail audit) {
		this.offers = offers;
		this.listings = listings;
		this.stock = stock;
		this.orders = orders;
		this.events = events;
		this.audit = audit;
	}

	/**
	 * Accepts an open offer: takes the quantity from the listing, makes the order and
	 * tells the other modules, all in one transaction. When one step fails, nothing is
	 * saved.
	 * @param revisionNo the version of the offer that the farmer looked at
	 * @throws NotFoundException when the offer is not on this farmer's listing (404)
	 * @throws ConflictException when the listing is not for sale or too little is left
	 * (409)
	 * @throws ApiException when the offer is not open any more, or the buyer changed it
	 * after the farmer looked at it (409)
	 */
	@Transactional
	public AnsweredOfferResponse accept(long offerId, long farmerId, int revisionNo) {
		long listingId = this.offers.findOnListingOf(farmerId, offerId)
			.orElseThrow(() -> new NotFoundException("Offer"))
			.listingId();
		// The listing is locked before the offer, as when the buyer changes an offer.
		// Another order would let the two wait for each other forever
		this.listings.findForUpdate(listingId, farmerId);
		OfferRow offer = this.offers.lockOnListingOf(farmerId, offerId)
			.orElseThrow(() -> new NotFoundException("Offer"));
		ReceivedOfferService.checkCanAnswer(offer, revisionNo);
		this.stock.sell(listingId, farmerId, offer.quantity());
		this.offers.answer(offerId, OfferStatus.ACCEPTED);
		long orderId = this.orders.insert(offerId);
		this.audit.offerAccepted(offer, orderId);
		this.events.publishEvent(new OfferAccepted(offerId, listingId, farmerId, offer.buyerId(), orderId));
		return new AnsweredOfferResponse(offerId, OfferStatus.ACCEPTED, orderId);
	}

}
