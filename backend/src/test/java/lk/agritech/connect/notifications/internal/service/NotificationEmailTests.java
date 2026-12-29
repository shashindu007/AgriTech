package lk.agritech.connect.notifications.internal.service;

import java.util.Locale;
import java.util.Map;

import lk.agritech.connect.accounts.EmailRecipient;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.shared.mail.Email;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/** The words of notification emails (ATC-087). Made-up people only. */
class NotificationEmailTests {

	private static final Map<String, String> ACCEPTED = Map.of("result", "ACCEPTED", "cropEn", "Test Beans", "cropSi",
			"බෝංචි");

	@Test
	void saysWhatHappenedWithALinkAndHowToStop() {
		Email email = email("EN", NotificationType.OFFER_UPDATE, ACCEPTED);

		assertThat(email.to()).isEqualTo("test.person@example.com");
		assertThat(email.subject()).isEqualTo("Your offer was accepted");
		assertThat(email.text()).isEqualTo("""
				Hello,

				Your offer was accepted (Test Beans)

				Open it on AgriTech Connect:
				https://agritech.example/market/orders/5

				--
				You get this email because you asked for emails about this kind of news.
				Stop all these emails:
				https://agritech.example/unsubscribe#code=test

				AgriTech Connect
				""");
		assertThat(email.unsubscribeUrl()).isEqualTo("https://agritech.example/api/stop?code=test");
	}

	@Test
	void usesTheLanguageOfTheUserAndEnglishForTamil() {
		assertThat(email("SI", NotificationType.OFFER_UPDATE, ACCEPTED).subject())
			.isEqualTo("ඔබේ මිල යෝජනාව පිළිගෙන ඇත");
		assertThat(email("SI", NotificationType.OFFER_UPDATE, ACCEPTED).text()).contains("බෝංචි");
		assertThat(email("TA", NotificationType.OFFER_UPDATE, ACCEPTED).subject()).isEqualTo("Your offer was accepted");
		// A crop without a Sinhala name still has a name
		assertThat(email("SI", NotificationType.OFFER_UPDATE, Map.of("cropEn", "Test Beans")).text())
			.contains("(Test Beans)");
	}

	@Test
	void namesTheKindOfWorkOfAReminder() {
		assertThat(email("EN", NotificationType.CROP_REMINDER, Map.of("work", "WATERING")).subject())
			.isEqualTo("It is time: Watering");
		assertThat(email("EN", NotificationType.CROP_REMINDER, Map.of()).subject()).isEqualTo("It is time: Farm work");
	}

	/**
	 * Nobody checks an address at registration. With their own words in the email,
	 * someone could write to a stranger through our server.
	 */
	@Test
	void hasNothingThatAUserTyped() {
		Email email = email("EN", NotificationType.CROP_REMINDER,
				Map.of("work", "WATERING", "title", "Call this number", "cropEn", "Test Beans"));

		assertThat(email.subject()).isEqualTo("It is time: Watering");
		assertThat(email.text()).startsWith("Hello,\n\nIt is time: Watering (Test Beans)\n")
			.doesNotContain("Call this number");
	}

	/**
	 * The reason of an administrator is only on the website: others may read an email.
	 */
	@Test
	void leavesOutTheReason() {
		Email email = email("EN", NotificationType.MODERATION, Map.of("result", "WARNED", "reason", "Test reason"));

		assertThat(email.subject()).isEqualTo("You have a warning from an administrator");
		assertThat(email.text()).doesNotContain("Test reason");
	}

	@ParameterizedTest
	@EnumSource(NotificationType.class)
	void everyTypeHasWordsAlsoForNewsItDoesNotKnow(NotificationType type) {
		for (String language : new String[] { "EN", "SI" }) {
			assertThat(email(language, type, Map.of("result", "SOMETHING_NEW")).subject()).isNotBlank();
		}
	}

	@Test
	void bothLanguagesHaveTheSameLines() {
		assertThat(NotificationEmail.words(Locale.of("si")).keySet())
			.isEqualTo(NotificationEmail.words(Locale.ENGLISH).keySet());
	}

	private static Email email(String language, NotificationType type, Map<String, String> params) {
		return NotificationEmail.of(new EmailRecipient("test.person@example.com", language), type, params,
				"https://agritech.example/market/orders/5", "https://agritech.example/unsubscribe#code=test",
				"https://agritech.example/api/stop?code=test");
	}

}
