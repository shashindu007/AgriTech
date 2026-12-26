package lk.agritech.connect.marketplace.internal.service;

import java.util.HashMap;
import java.util.Map;

import lk.agritech.connect.marketplace.events.OfferAccepted;
import lk.agritech.connect.marketplace.events.OfferExpiring;
import lk.agritech.connect.marketplace.events.OfferRejected;
import lk.agritech.connect.marketplace.events.OfferSubmitted;
import lk.agritech.connect.marketplace.events.OfferUpdated;
import lk.agritech.connect.marketplace.events.OfferWithdrawn;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Tells the farmer or the buyer what the other side did with an offer (ATC-069).
 * <p>
 * It runs inside the transaction of the change, so there is never a notification about a
 * change that was undone, and none gets lost. It is here and not in the notifications
 * module, because crops already depends on that module: listening from there would make a
 * circle.
 */
@Component
class MarketplaceNotificationListener {

	private final NotificationsApi notifications;

	private final ListingQueries listings;

	MarketplaceNotificationListener(NotificationsApi notifications, ListingQueries listings) {
		this.notifications = notifications;
		this.listings = listings;
	}

	@EventListener
	void on(OfferSubmitted event) {
		aboutOffer(event.farmerId(), "SUBMITTED", event.listingId(), receivedOffers(event.listingId()),
				key(event.offerId(), "submitted"));
	}

	/** Every version is news of its own. */
	@EventListener
	void on(OfferUpdated event) {
		aboutOffer(event.farmerId(), "UPDATED", event.listingId(), receivedOffers(event.listingId()),
				key(event.offerId(), "updated:" + event.revisionNo()));
	}

	@EventListener
	void on(OfferWithdrawn event) {
		aboutOffer(event.farmerId(), "WITHDRAWN", event.listingId(), receivedOffers(event.listingId()),
				key(event.offerId(), "withdrawn"));
	}

	@EventListener
	void on(OfferAccepted event) {
		aboutOffer(event.buyerId(), "ACCEPTED", event.listingId(), "/market/orders/" + event.orderId(),
				key(event.offerId(), "accepted"));
	}

	@EventListener
	void on(OfferRejected event) {
		aboutOffer(event.buyerId(), "REJECTED", event.listingId(), "/market/offers?status=REJECTED",
				key(event.offerId(), "rejected"));
	}

	/** The farmer can still answer, and the buyer can still choose a later last day. */
	@EventListener
	void on(OfferExpiring event) {
		String key = key(event.offerId(), "ends:" + event.expiresAt().getEpochSecond());
		aboutOffer(event.farmerId(), "ENDS_TODAY_FARMER", event.listingId(), receivedOffers(event.listingId()), key);
		aboutOffer(event.buyerId(), "ENDS_TODAY_BUYER", event.listingId(), "/market/offers", key);
	}

	private void aboutOffer(long userId, String result, long listingId, String link, String eventKey) {
		send(userId, NotificationType.OFFER_UPDATE, result, listingId, link, eventKey);
	}

	private void send(long userId, NotificationType type, String result, long listingId, String link, String eventKey) {
		Map<String, String> params = new HashMap<>();
		params.put("result", result);
		TranslatedNames crop = this.listings.findCrop(listingId);
		putIfKnown(params, "cropEn", crop.nameEn());
		putIfKnown(params, "cropSi", crop.nameSi());
		putIfKnown(params, "cropTa", crop.nameTa());
		this.notifications.send(new NewNotification(userId, type, params, link, eventKey));
	}

	private static String receivedOffers(long listingId) {
		return "/market/listings/" + listingId + "/offers";
	}

	private static String key(long offerId, String what) {
		return "offer:" + offerId + ":" + what;
	}

	private static void putIfKnown(Map<String, String> params, String name, String value) {
		if (value != null) {
			params.put(name, value);
		}
	}

}
