package lk.agritech.connect.notifications;

/**
 * What a notification is about (ATC-085). The website has a text for each type in
 * {@code notifications.json}. Users can switch most types off (ATC-086).
 */
public enum NotificationType {

	/** Planned farm work is due (crops). */
	CROP_REMINDER,

	/** A weather alert for a crop (weather, ATC-038). */
	WEATHER_ALERT,

	/** Something changed about an offer (marketplace, ATC-069). */
	OFFER_UPDATE,

	/** An order has a new status (marketplace). */
	ORDER_STATUS,

	/** A price reached the wanted level (prices). */
	PRICE_ALERT,

	/** An administrator decided a verification request (accounts, ATC-008). */
	VERIFICATION_RESULT,

	/** An administrator handled a report (admin, ATC-092). */
	MODERATION,

	/**
	 * An administrator published or sent back advice of an officer (guidance, ATC-041).
	 */
	GUIDANCE_REVIEW

}
