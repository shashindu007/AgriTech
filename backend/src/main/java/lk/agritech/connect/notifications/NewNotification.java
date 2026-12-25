package lk.agritech.connect.notifications;

import java.util.Map;

/**
 * Something to tell one user.
 *
 * @param userId who gets it
 * @param params values for the text on the website, for example the name of the crop.
 * Leave out what is not known; never put a phone number, an address or a farm location
 * here
 * @param link the page with the related record, for example {@code /farm/reminders}
 * @param eventKey what happened, for example {@code offer:17:accepted}. The same user
 * gets the same key only once
 */
public record NewNotification(long userId, NotificationType type, Map<String, String> params, String link,
		String eventKey) {

	public NewNotification {
		params = Map.copyOf(params);
		if (!link.startsWith("/") || link.startsWith("//")) {
			throw new IllegalArgumentException("The link must be a page of this website");
		}
	}

}
