package lk.agritech.connect.notifications.internal.service;

import java.util.Map;

import lk.agritech.connect.accounts.EmailRecipient;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.shared.mail.Email;

/**
 * The email about one notification (ATC-087), in the user's language: what happened, a
 * link and how to stop. {@link NotificationWords} has the words.
 */
final class NotificationEmail {

	private NotificationEmail() {
	}

	/**
	 * @param link the page of the website with the news
	 * @param stopLink the page where one button stops all emails
	 * @param stopUrl the address for the "Unsubscribe" button of a mail program
	 */
	static Email of(EmailRecipient to, NotificationType type, Map<String, String> params, String link, String stopLink,
			String stopUrl) {
		NotificationWords words = NotificationWords.in(to.language());
		String news = words.news(type, params);
		String crop = words.crop(params);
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
				""".formatted(words.line("hello"), (crop != null) ? news + " (" + crop + ")" : news,
				words.line("openIt"), link, words.line("why"), words.line("stop"), stopLink);
		return new Email(to.email(), news, text, stopUrl);
	}

}
