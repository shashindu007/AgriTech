package lk.agritech.connect.marketplace.internal.service;

import lk.agritech.connect.accounts.events.UserSuspended;
import lk.agritech.connect.marketplace.events.OfferEnded;
import lk.agritech.connect.marketplace.events.OfferWithdrawn;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries;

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

	SuspendedTraderListener(ListingQueries listings, OfferQueries offers, ApplicationEventPublisher events) {
		this.listings = listings;
		this.offers = offers;
		this.events = events;
	}

	@EventListener
	void on(UserSuspended event) {
		// The listings are locked before the offers, as when an offer is accepted
		this.listings.pauseAll(event.userId());
		this.offers.endOnListingsOf(event.userId())
			.forEach((offer) -> this.events
				.publishEvent(new OfferEnded(offer.id(), offer.listingId(), offer.buyerId())));
		this.offers.withdrawAll(event.userId())
			.forEach((offer) -> this.events
				.publishEvent(new OfferWithdrawn(offer.id(), offer.listingId(), offer.farmerId(), offer.buyerId())));
	}

}
