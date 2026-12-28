package lk.agritech.connect.admin.internal.service;

import java.util.HashMap;
import java.util.Map;

import lk.agritech.connect.marketplace.ModeratedListing;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.stereotype.Component;

/**
 * Tells users about a decision (ATC-092, ATC-093), inside its transaction. The reported
 * user never hears who sent a report, and the reporter never hears what was decided. A
 * suspended user gets an email from the accounts module instead.
 */
@Component
class ModerationNotifier {

	private static final String MY_LISTINGS = "/market/listings";

	private static final String RULES = "/market/terms";

	private final NotificationsApi notifications;

	ModerationNotifier(NotificationsApi notifications) {
		this.notifications = notifications;
	}

	void reportReviewed(long reporterId, long actionId) {
		send(reporterId, "REPORT_REVIEWED", Map.of(), RULES, actionId);
	}

	void warned(long userId, String reason, long actionId) {
		send(userId, "WARNED", Map.of("reason", reason), RULES, actionId);
	}

	void listingHidden(ModeratedListing listing, String reason, long actionId) {
		Map<String, String> params = crop(listing);
		params.put("reason", reason);
		send(listing.sellerId(), "LISTING_HIDDEN", params, MY_LISTINGS, actionId);
	}

	void listingRemoved(ModeratedListing listing, String reason, long actionId) {
		Map<String, String> params = crop(listing);
		params.put("reason", reason);
		send(listing.sellerId(), "LISTING_REMOVED", params, MY_LISTINGS, actionId);
	}

	void listingShownAgain(ModeratedListing listing, long actionId) {
		send(listing.sellerId(), "LISTING_SHOWN_AGAIN", crop(listing), MY_LISTINGS, actionId);
	}

	private void send(long userId, String result, Map<String, String> values, String link, long actionId) {
		Map<String, String> params = new HashMap<>(values);
		params.put("result", result);
		this.notifications.send(new NewNotification(userId, NotificationType.MODERATION, params, link,
				"moderation:" + actionId + ":" + result));
	}

	private static Map<String, String> crop(ModeratedListing listing) {
		TranslatedNames crop = listing.crop();
		Map<String, String> params = new HashMap<>();
		putIfKnown(params, "cropEn", crop.nameEn());
		putIfKnown(params, "cropSi", crop.nameSi());
		putIfKnown(params, "cropTa", crop.nameTa());
		return params;
	}

	private static void putIfKnown(Map<String, String> params, String name, String value) {
		if (value != null) {
			params.put(name, value);
		}
	}

}
