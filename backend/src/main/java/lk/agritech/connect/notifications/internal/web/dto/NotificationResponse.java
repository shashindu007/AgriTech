package lk.agritech.connect.notifications.internal.web.dto;

import java.time.Instant;
import java.util.Map;

/**
 * One notification. The website makes the text from the type and params.
 *
 * @param type a {@code NotificationType}, for example {@code CROP_REMINDER}
 * @param link the page with the related record
 */
public record NotificationResponse(long id, String type, Map<String, String> params, String link, Instant createdAt,
		boolean read) {

}
