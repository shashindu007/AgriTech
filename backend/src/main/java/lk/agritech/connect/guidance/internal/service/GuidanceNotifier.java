package lk.agritech.connect.guidance.internal.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.guidance.internal.repository.AdminArticleRow;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;

import org.springframework.stereotype.Component;

/**
 * Tells an agricultural officer what was decided about their advice (ATC-041), inside the
 * transaction of the decision. Administrators write articles too, but they see the review
 * list, so they get no notification.
 */
@Component
class GuidanceNotifier {

	private static final String OFFICER = "OFFICER";

	private final NotificationsApi notifications;

	private final AccountsApi accounts;

	GuidanceNotifier(NotificationsApi notifications, AccountsApi accounts) {
		this.notifications = notifications;
		this.accounts = accounts;
	}

	/** Farmers can read the advice now. */
	void published(AdminArticleRow article) {
		send(article, "PUBLISHED", Map.of());
	}

	/** The officer has to change something first; the review note says what. */
	void sentBack(AdminArticleRow article) {
		send(article, "SENT_BACK", Map.of("reason", article.reviewNote()));
	}

	private void send(AdminArticleRow article, String result, Map<String, String> values) {
		Long author = article.authorId();
		if (author == null || !this.accounts.findVerified(List.of(author), OFFICER).contains(author)) {
			return;
		}
		Map<String, String> params = new HashMap<>(values);
		params.put("result", result);
		params.put("title", article.content().title());
		// With the time of the decision, because the same article can be sent back again
		this.notifications.send(
				new NewNotification(author, NotificationType.GUIDANCE_REVIEW, params, "/guidance/mine/" + article.id(),
						"guidance:" + article.id() + ":" + result + ":" + article.updatedAt()));
	}

}
