package lk.agritech.connect.marketplace.internal.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.marketplace.Trade;
import lk.agritech.connect.marketplace.internal.domain.ListingStatus;
import lk.agritech.connect.marketplace.internal.domain.OfferStatus;
import lk.agritech.connect.marketplace.internal.domain.OrderStatus;
import lk.agritech.connect.marketplace.internal.domain.OrderStep;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.EndedOffer;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.NewOffer;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.OfferRow;
import lk.agritech.connect.marketplace.internal.repository.OrderQueries.OrderRow;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.stereotype.Component;

/**
 * The one place where the marketplace records changes for the audit history: listings
 * (ATC-097), offers and orders (ATC-075). Each method is called inside the transaction
 * that saves the change.
 * <p>
 * The notes of an offer and the reason of a cancelled order are never copied. People may
 * write a phone number or an address there, and these rows can never be deleted. Both
 * sides still see them in the offer and the order.
 */
@Component
class MarketplaceAuditTrail {

	/** Audit action names. Never rename them: old rows keep the old name. */
	static final String LISTING_HIDDEN = "LISTING_HIDDEN";

	static final String LISTING_SHOWN_AGAIN = "LISTING_SHOWN_AGAIN";

	static final String LISTING_REMOVED = "LISTING_REMOVED";

	static final String OFFER_SENT = "OFFER_SENT";

	static final String OFFER_CHANGED = "OFFER_CHANGED";

	static final String OFFER_WITHDRAWN = "OFFER_WITHDRAWN";

	static final String OFFER_ACCEPTED = "OFFER_ACCEPTED";

	static final String OFFER_REJECTED = "OFFER_REJECTED";

	static final String OFFER_EXPIRED = "OFFER_EXPIRED";

	/** The offer was closed because of something else, see {@link EndedBecause}. */
	static final String OFFER_ENDED = "OFFER_ENDED";

	static final String ORDER_CREATED = "ORDER_CREATED";

	static final String ORDER_DATE_SUGGESTED = "ORDER_DATE_SUGGESTED";

	static final String ORDER_DATE_CONFIRMED = "ORDER_DATE_CONFIRMED";

	static final String ORDER_QUANTITY_ENTERED = "ORDER_QUANTITY_ENTERED";

	static final String ORDER_COMPLETED = "ORDER_COMPLETED";

	static final String ORDER_CANCELLED = "ORDER_CANCELLED";

	private static final String STATUS = "status";

	/** Why the system closed an open offer. */
	enum EndedBecause {

		LISTING_REMOVED, FARMER_SUSPENDED, BUYER_SUSPENDED

	}

	private final AuditLog audit;

	MarketplaceAuditTrail(AuditLog audit) {
		this.audit = audit;
	}

	void listingHidden(long listingId, ListingStatus before, long adminId, String reason) {
		listing(LISTING_HIDDEN, listingId, before, ListingStatus.HIDDEN, adminId, reason);
	}

	void listingShownAgain(long listingId, ListingStatus after, long adminId, String reason) {
		listing(LISTING_SHOWN_AGAIN, listingId, ListingStatus.HIDDEN, after, adminId, reason);
	}

	void listingRemoved(long listingId, ListingStatus before, long adminId, String reason) {
		listing(LISTING_REMOVED, listingId, before, ListingStatus.REMOVED, adminId, reason);
	}

	void offerSent(long offerId, NewOffer offer) {
		offer(OFFER_SENT, offerId, offer.buyerId(), null, OfferTerms.of(offer, null));
	}

	void offerChanged(OfferRow before, NewOffer after) {
		offer(OFFER_CHANGED, before.id(), after.buyerId(), OfferTerms.of(before), OfferTerms.of(after, before.notes()));
	}

	void offerWithdrawn(long offerId, long buyerId) {
		offerClosed(OFFER_WITHDRAWN, offerId, buyerId, OfferStatus.WITHDRAWN);
	}

	void offerRejected(OfferRow offer) {
		offerClosed(OFFER_REJECTED, offer.id(), offer.farmerId(), OfferStatus.REJECTED);
	}

	/** Two rows: the offer is closed, and the order begins with the same terms. */
	void offerAccepted(OfferRow offer, long orderId) {
		offerClosed(OFFER_ACCEPTED, offer.id(), offer.farmerId(), OfferStatus.ACCEPTED);
		order(ORDER_CREATED, orderId, offer.farmerId(), null, new OrderTerms(OrderStatus.OFFER_ACCEPTED, offer.id(),
				offer.pricePerUnit(), offer.quantity(), offer.totalValue()));
	}

	/** Their time was over. Nobody did it, so there is no actor. */
	void offersExpired(List<Long> offerIds) {
		offerIds.forEach((id) -> offerClosed(OFFER_EXPIRED, id, null, OfferStatus.EXPIRED));
	}

	void offersEnded(List<EndedOffer> ended, OfferStatus status, EndedBecause because) {
		ended.forEach((offer) -> offer(OFFER_ENDED, offer.id(), null, Map.of(STATUS, OfferStatus.PENDING),
				Map.of(STATUS, status, "because", because)));
	}

	/** The farmer suggested the collection date or the buyer confirmed it. */
	void orderDate(OrderStep step, OrderRow order, LocalDate date, long userId) {
		order((step == OrderStep.CONFIRM_DATE) ? ORDER_DATE_CONFIRMED : ORDER_DATE_SUGGESTED, order.id(), userId,
				new CollectionDay(order.status(), order.collectionDate()), new CollectionDay(step.to(), date));
	}

	void finalQuantityEntered(OrderRow order, BigDecimal quantity, long userId) {
		order(ORDER_QUANTITY_ENTERED, order.id(), userId, new HandedOver(order.status(), order.finalQuantity(), null),
				new HandedOver(order.status(), quantity, null));
	}

	void orderCompleted(OrderRow order, BigDecimal total, long userId) {
		order(ORDER_COMPLETED, order.id(), userId,
				new HandedOver(order.status(), order.quantity(), order.totalAmount()),
				new HandedOver(OrderStatus.COMPLETED, order.finalQuantity(), total));
	}

	void orderCancelled(OrderRow order, long userId) {
		order(ORDER_CANCELLED, order.id(), userId, Map.of(STATUS, order.status()),
				Map.of(STATUS, OrderStatus.CANCELLED));
	}

	private void listing(String action, long listingId, ListingStatus before, ListingStatus after, long adminId,
			String reason) {
		this.audit.record(new AuditEntry(adminId, action, "produce_listings", listingId, reason, Map.of(STATUS, before),
				Map.of(STATUS, after)));
	}

	private void offerClosed(String action, long offerId, Long actorId, OfferStatus after) {
		offer(action, offerId, actorId, Map.of(STATUS, OfferStatus.PENDING), Map.of(STATUS, after));
	}

	private void offer(String action, long offerId, Long actorId, Object before, Object after) {
		this.audit.record(new AuditEntry(actorId, action, Trade.OFFERS, offerId, null, before, after));
	}

	private void order(String action, long orderId, long actorId, Object before, Object after) {
		this.audit.record(new AuditEntry(actorId, action, Trade.ORDERS, orderId, null, before, after));
	}

	/** What a buyer offers. */
	private record OfferTerms(BigDecimal pricePerUnit, BigDecimal quantity, BigDecimal total, Instant expiresAt,
			Notes notes) {

		static OfferTerms of(OfferRow offer) {
			return new OfferTerms(offer.pricePerUnit(), offer.quantity(), offer.totalValue(), offer.expiresAt(),
					Notes.of(null, offer.notes()));
		}

		/** The new terms. {@code notesBefore} is null for a new offer. */
		static OfferTerms of(NewOffer offer, String notesBefore) {
			return new OfferTerms(offer.pricePerUnit(), offer.quantity(), offer.totalValue(), offer.expiresAt(),
					Notes.of(notesBefore, offer.notes()));
		}

	}

	/** What happened to the notes, without what they say. */
	private enum Notes {

		NONE, GIVEN, CHANGED;

		static Notes of(String before, String after) {
			if (after == null) {
				return NONE;
			}
			return (before == null || before.equals(after)) ? GIVEN : CHANGED;
		}

	}

	private record OrderTerms(OrderStatus status, long offerId, BigDecimal pricePerUnit, BigDecimal quantity,
			BigDecimal total) {

	}

	private record CollectionDay(OrderStatus status, LocalDate collectionDate) {

	}

	/** The quantity that was handed over; the total only when the order is completed. */
	private record HandedOver(OrderStatus status, BigDecimal quantity, BigDecimal total) {

	}

}
