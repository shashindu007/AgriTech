package lk.agritech.connect.marketplace.internal.service;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.marketplace.ListingModerationApi;
import lk.agritech.connect.marketplace.ModeratedListing;
import lk.agritech.connect.marketplace.internal.domain.ListingStatus;
import lk.agritech.connect.marketplace.internal.domain.OrderStatus;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.OrderQueries;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Administrators hide a listing and show it again (ATC-092). */
@Service
class ListingModerationService implements ListingModerationApi {

	static final String NOT_ON_MARKET = "This listing is not on the market any more, so it cannot be hidden.";

	static final String NOT_HIDDEN = "This listing is not hidden.";

	private static final Set<OrderStatus> FINISHED = EnumSet.of(OrderStatus.COMPLETED, OrderStatus.CANCELLED);

	private final ListingQueries listings;

	private final OrderQueries orders;

	private final MarketplaceAuditTrail audit;

	ListingModerationService(ListingQueries listings, OrderQueries orders, MarketplaceAuditTrail audit) {
		this.listings = listings;
		this.orders = orders;
		this.audit = audit;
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

	private ListingStatus lock(long listingId) {
		return this.listings.lockStatus(listingId).orElseThrow(() -> new NotFoundException("Listing"));
	}

}
