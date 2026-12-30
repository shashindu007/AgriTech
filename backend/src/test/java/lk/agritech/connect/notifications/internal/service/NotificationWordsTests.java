package lk.agritech.connect.notifications.internal.service;

import java.time.Instant;
import java.util.Map;

import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries.DueDelivery;
import lk.agritech.connect.notifications.internal.service.PushDeliveryService.PushMessage;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What a push message says (ATC-088). {@link NotificationEmailTests} has the emails. */
class NotificationWordsTests {

	@Test
	void saysWhatHappenedInTheLanguageOfTheUser() {
		Map<String, String> params = Map.of("result", "ACCEPTED", "cropEn", "Test Beans", "cropSi", "බෝංචි");

		assertThat(message("EN", NotificationType.OFFER_UPDATE, params))
			.isEqualTo(new PushMessage(7, "Your offer was accepted", "Test Beans", "/market/orders/5"));
		assertThat(message("SI", NotificationType.OFFER_UPDATE, params))
			.isEqualTo(new PushMessage(7, "ඔබේ මිල යෝජනාව පිළිගෙන ඇත", "බෝංචි", "/market/orders/5"));
	}

	/** Everybody near a locked phone can read it. */
	@Test
	void hasNoReasonAndNothingThatAUserTyped() {
		assertThat(message("EN", NotificationType.MODERATION, Map.of("result", "WARNED", "reason", "Test reason")))
			.isEqualTo(new PushMessage(7, "You have a warning from an administrator", null, "/market/orders/5"));
		assertThat(message("TA", NotificationType.CROP_REMINDER, Map.of("work", "WATERING", "title", "My own words")))
			.isEqualTo(new PushMessage(7, "It is time: Watering", null, "/market/orders/5"));
	}

	private static PushMessage message(String language, NotificationType type, Map<String, String> params) {
		return PushMessage.of(new DueDelivery(1, 1, 7, 2, type, params, "/market/orders/5", Instant.EPOCH, false),
				NotificationWords.in(language));
	}

}
