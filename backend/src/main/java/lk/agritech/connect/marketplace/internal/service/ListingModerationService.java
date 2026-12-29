package lk.agritech.connect.marketplace.internal.service;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.crops.HarvestsApi;
import lk.agritech.connect.marketplace.ListingModerationApi;
import lk.agritech.connect.marketplace.ModeratedListing;
import lk.agritech.connect.marketplace.ModeratedStatus;
import lk.agritech.connect.marketplace.events.OfferEnded;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.domain.ListingStatus;
import lk.agritech.connect.marketplace.internal.domain.OfferStatus;
import lk.agritech.connect.marketplace.internal.domain.OrderStatus;
import lk.agritech.connect.marketplace.internal.domain.SearchWords;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries.ListingRow;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.EndedOffer;
import lk.agritech.connect.marketplace.internal.repository.OrderQueries;
import lk.agritech.connect.marketplace.internal.service.MarketplaceAuditTrail.EndedBecause;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Administrators hide a listing, show it again (ATC-092) or remove it (ATC-093). */
@Service
class ListingModerationService implements ListingModerationApi {

	static final String NOT_ON_MARKET = "This listing is not on the market any more, so it cannot be hidden.";

	static final String NOT_HIDDEN = "This listing is not hidden.";

	static final String NOT_REMOVABLE = "This listing is a draft or is over already, so it cannot be removed.";

	private static final Set<OrderStatus> FINISHED = EnumSet.of(OrderStatus.COMPLETED, OrderStatus.CANCELLED);

	private final ListingQueries listings;

	private final OrderQueries orders;

	private final OfferQueries offers;

	private final HarvestsApi harvests;

	private final MarketplaceAuditTrail audit;

	private final ApplicationEventPublisher events;

	ListingModerationService(ListingQueries listings, OrderQueries orders, OfferQueries offers, HarvestsApi harvests,
			MarketplaceAuditTrail audit, ApplicationEventPublisher events) {
		this.listings = listings;
		this.orders = orders;
		this.offers = offers;
		this.harvests = harvests;
		this.audit = audit;
		this.events = events;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, ModeratedListing> findListings(Collection<Long> listingIds) {
		return listingIds.isEmpty() ? Map.of()
				: this.listings.findForModeration(listingIds)
					.stream()
					.collect(Collectors.toMap(ModeratedListing::id, Function.identity()));
	}

	@Override
	@Transactional(readOnly = true)
	public List<ModeratedListing> searchListings(ModeratedStatus status, String text, int limit, long offset) {
		return this.listings.searchForModeration(status, SearchWords.of(text), limit, offset);
	}

	@Override
	@Transactional(readOnly = true)
	public long countListings(ModeratedStatus status, String text) {
		return this.listings.countForModeration(status, SearchWords.of(text));
	}

	@Override
	@Transactional(readOnly = true)
	public long countOpenOrders(long userId) {
		return this.orders.countMine(userId)
			.entrySet()
			.stream()
			.filter((entry) -> !FINISHED.contains(entry.getKey()))
			.mapToLong(Map.Entry::getValue)
			.sum();
	}

	@Override
	@Transactional
	public void hide(long listingId, long adminId, String reason) {
		ListingStatus now = lock(listingId);
		// Active or paused: a draft was never public, and the others are over
		if (!now.canSell()) {
			throw new ConflictException(NOT_ON_MARKET);
		}
		this.listings.updateStatus(listingId, ListingStatus.HIDDEN);
		this.audit.listingHidden(listingId, now, adminId, reason);
	}

	@Override
	@Transactional
	public void showAgain(long listingId, long adminId, String reason) {
		if (lock(listingId) != ListingStatus.HIDDEN) {
			throw new ConflictException(NOT_HIDDEN);
		}
		this.listings.updateStatus(listingId, ListingStatus.PAUSED);
		this.audit.listingShownAgain(listingId, ListingStatus.PAUSED, adminId, reason);
	}

	@Override
	@Transactional
	public void remove(long listingId, long adminId, String reason) {
		ListingRow listing = lockRow(listingId);
		if (!listing.status().canBeRemoved()) {
			throw new ConflictException(NOT_REMOVABLE);
		}
		this.listings.updateStatus(listingId, ListingStatus.REMOVED);
		// As when the farmer closes it. Planned produce has no harvest yet
		if (listing.kind() == ListingKind.HARVESTED && listing.quantityAvailable().signum() > 0) {
			this.harvests.release(listing.harvestId(), listing.quantityAvailable());
		}
		// The listing is locked before its offers, as when an offer is accepted
		List<EndedOffer> ended = this.offers.endOnListing(listingId);
		this.audit.offersEnded(ended, OfferStatus.REJECTED, EndedBecause.LISTING_REMOVED);
		ended.forEach(
				(offer) -> this.events.publishEvent(new OfferEnded(offer.id(), offer.listingId(), offer.buyerId())));
		this.audit.listingRemoved(listingId, listing.status(), adminId, reason);
	}

	/** The seller of a listing never changes, so it can be read before the lock. */
	private ListingRow lockRow(long listingId) {
		return this.listings.findForModeration(Set.of(listingId))
			.stream()
			.findFirst()
			.flatMap((found) -> this.listings.findForUpdate(listingId, found.sellerId()))
			.orElseThrow(() -> new NotFoundException("Listing"));
	}

	private ListingStatus lock(long listingId) {
		return this.listings.lockStatus(listingId).orElseThrow(() -> new NotFoundException("Listing"));
	}

}
