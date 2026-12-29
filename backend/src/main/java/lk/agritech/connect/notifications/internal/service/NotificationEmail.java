package lk.agritech.connect.notifications.internal.service;

import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

import lk.agritech.connect.accounts.EmailRecipient;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.shared.mail.Email;

/**
 * The email about one notification (ATC-087), in the user's language: what happened, a
 * link and how to stop. The words are in {@code email_en.properties} and
 * {@code email_si.properties}. Tamil gets the English text until a Tamil translation is
 * checked.
 * <p>
 * An address is not checked when somebody registers, so this email can reach a stranger.
 * That is why it has only our own words: no name, and nothing that a user typed.
 */
final class NotificationEmail {

	private static final ResourceBundle ENGLISH = words(Locale.ENGLISH);

	private static final ResourceBundle SINHALA = words(Locale.of("si"));

	private NotificationEmail() {
	}

	/**
	 * @param link the page of the website with the news
	 * @param stopLink the page where one button stops all emails
	 * @param stopUrl the address for the "Unsubscribe" button of a mail program
	 */
	static Email of(EmailRecipient to, NotificationType type, Map<String, String> params, String link, String stopLink,
			String stopUrl) {
		boolean sinhala = "SI".equals(to.language());
		ResourceBundle words = sinhala ? SINHALA : ENGLISH;
		String news = news(words, type, params);
		String crop = sinhala ? params.getOrDefault("cropSi", params.get("cropEn")) : params.get("cropEn");
		String text = """
				%s

				%s

				%s
				%s

				--
				%s
				%s
				%s

				AgriTech Connect
				""".formatted(words.getString("hello"), (crop != null) ? news + " (" + crop + ")" : news,
				words.getString("openIt"), link, words.getString("why"), words.getString("stop"), stopLink);
		return new Email(to.email(), news, text, stopUrl);
	}

	/** One line, because it is also the subject. */
	private static String news(ResourceBundle words, NotificationType type, Map<String, String> params) {
		String exact = type + "." + params.get("result");
		String line = words.getString(words.containsKey(exact) ? exact : type.name());
		return line.replace("{work}", work(words, params));
	}

	/** The kind of work, never the words of the farmer for it. */
	private static String work(ResourceBundle words, Map<String, String> params) {
		String kind = "work." + params.get("work");
		return words.getString(words.containsKey(kind) ? kind : "work.OTHER");
	}

	/** Never another language than the one asked for. */
	static ResourceBundle words(Locale language) {
		return ResourceBundle.getBundle("lk.agritech.connect.notifications.email", language,
				ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
	}

}
