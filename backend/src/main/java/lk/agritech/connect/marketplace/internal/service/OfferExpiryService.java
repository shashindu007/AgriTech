package lk.agritech.connect.marketplace.internal.service;

import java.time.Instant;

import lk.agritech.connect.marketplace.events.OfferExpiring;
import lk.agritech.connect.marketplace.internal.domain.OfferRules;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What happens to open offers when time passes (ATC-067). */
@Service
public class OfferExpiryService {

	private final OfferQueries offers;

	private final ApplicationEventPublisher events;

	private final MarketplaceAuditTrail audit;

	OfferExpiryService(OfferQueries offers, ApplicationEventPublisher events, MarketplaceAuditTrail audit) {
		this.offers = offers;
		this.events = events;
		this.audit = audit;
	}

	/**
	 * Marks every open offer whose time is over as expired. It is safe to run it again,
	 * and an answer of the farmer that is being saved is never changed.
	 */
	@Transactional
	public void expireOver() {
		this.audit.offersExpired(this.offers.expireOver());
	}

	/**
	 * Sends {@link OfferExpiring} for every open offer that ends today in Sri Lanka. All
	 * events are saved, or none, so a run that fails can start again.
	 */
	@Transactional
	public void tellEndingToday() {
		this.offers.findEndingUntil(OfferRules.endOfToday(Instant.now()))
			.forEach((offer) -> this.events.publishEvent(new OfferExpiring(offer.id(), offer.listingId(),
					offer.farmerId(), offer.buyerId(), offer.expiresAt())));
	}

}
