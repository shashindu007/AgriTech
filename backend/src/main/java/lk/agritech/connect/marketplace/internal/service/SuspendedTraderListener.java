package lk.agritech.connect.marketplace.internal.service;

import java.util.List;

import lk.agritech.connect.accounts.events.UserSuspended;
import lk.agritech.connect.marketplace.events.OfferEnded;
import lk.agritech.connect.marketplace.events.OfferWithdrawn;
import lk.agritech.connect.marketplace.internal.domain.OfferStatus;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.EndedOffer;
import lk.agritech.connect.marketplace.internal.service.MarketplaceAuditTrail.EndedBecause;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * A suspended user cannot trade (ATC-092): the listings are paused, and every open offer
 * from or to this user ends. Orders stay, because the other side counts on them and can
 * still cancel.
 * <p>
 * It runs inside the transaction of the suspension, so an account is never suspended
 * while its listings are still for sale.
 */
@Component
class SuspendedTraderListener {

	private final ListingQueries listings;

	private final OfferQueries offers;

	private final ApplicationEventPublisher events;

	private final MarketplaceAuditTrail audit;

	SuspendedTraderListener(ListingQueries listings, OfferQueries offers, ApplicationEventPublisher events,
			MarketplaceAuditTrail audit) {
		this.listings = listings;
		this.offers = offers;
		this.events = events;
		this.audit = audit;
	}

	@EventListener
	void on(UserSuspended event) {
		// The listings are locked before the offers, as when an offer is accepted
		this.listings.pauseAll(event.userId());
		List<EndedOffer> received = this.offers.endOnListingsOf(event.userId());
		this.audit.offersEnded(received, OfferStatus.REJECTED, EndedBecause.FARMER_SUSPENDED);
		received.forEach(
				(offer) -> this.events.publishEvent(new OfferEnded(offer.id(), offer.listingId(), offer.buyerId())));
		List<EndedOffer> sent = this.offers.withdrawAll(event.userId());
		this.audit.offersEnded(sent, OfferStatus.WITHDRAWN, EndedBecause.BUYER_SUSPENDED);
		sent.forEach((offer) -> this.events
			.publishEvent(new OfferWithdrawn(offer.id(), offer.listingId(), offer.farmerId(), offer.buyerId())));
	}

}
