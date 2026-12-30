package lk.agritech.connect.notifications.internal.service;

import java.time.Instant;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.notifications.internal.domain.DeliveryChannel;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries.DueDelivery;
import lk.agritech.connect.notifications.internal.repository.PushSubscriptionQueries;
import lk.agritech.connect.notifications.internal.repository.PushSubscriptionQueries.Browser;
import lk.agritech.connect.notifications.internal.service.PushClient.Answer;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.stereotype.Service;

/**
 * Sends the push messages that wait, each to all browsers of its user (ATC-088). When one
 * browser took it, it counts as sent. After a failure everywhere it goes to all of them
 * again; the service worker shows the same notification only once.
 */
@Service
public class PushDeliveryService {

	private final DeliveryRunner runner;

	private final PushSubscriptionQueries subscriptions;

	private final AccountsApi accounts;

	private final PushClient client;

	private final PushProperties keys;

	private final JsonMapper json;

	PushDeliveryService(DeliveryRunner runner, PushSubscriptionQueries subscriptions, AccountsApi accounts,
			PushClient client, PushProperties keys, JsonMapper json) {
		this.runner = runner;
		this.subscriptions = subscriptions;
		this.accounts = accounts;
		this.client = client;
		this.keys = keys;
		this.json = json;
	}

	public void sendDue() {
		this.runner.sendDue(DeliveryChannel.PUSH, this::send);
	}

	private DeliveryOutcome send(DueDelivery due, Instant now) {
		String language = this.accounts.findNewsLanguage(due.userId()).orElse(null);
		if (due.read() || language == null || !this.keys.configured()) {
			return DeliveryOutcome.SKIPPED;
		}
		byte[] message = this.json.writeValueAsBytes(PushMessage.of(due, NotificationWords.in(language)));
		boolean taken = false;
		String problem = null;
		for (Browser browser : this.subscriptions.findAll(due.userId())) {
			Answer answer = this.client.send(message, browser, now);
			if (answer.gone()) {
				this.subscriptions.forget(browser.id());
			}
			else if (answer.problem() != null) {
				problem = answer.problem();
			}
			else {
				taken = true;
			}
		}
		if (taken) {
			return DeliveryOutcome.SENT;
		}
		return (problem != null) ? DeliveryOutcome.failed(problem) : DeliveryOutcome.SKIPPED;
	}

	/**
	 * What the service worker of the website gets
	 * ({@code frontend/public/push-worker.js}).
	 *
	 * @param id the notification, so the same one is never shown twice
	 * @param body the crop, or null
	 * @param link a page of the website
	 */
	record PushMessage(long id, String title, String body, String link) {

		static PushMessage of(DueDelivery due, NotificationWords words) {
			return new PushMessage(due.notificationId(), words.news(due.type(), due.params()), words.crop(due.params()),
					due.link());
		}

	}

}
