package lk.agritech.connect.notifications.internal.service;

import java.time.Duration;
import java.time.Instant;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.accounts.EmailRecipient;
import lk.agritech.connect.notifications.internal.domain.DeliveryChannel;
import lk.agritech.connect.notifications.internal.domain.DeliveryRules;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries.DueDelivery;
import lk.agritech.connect.notifications.internal.service.UnsubscribeService.StopLinks;
import lk.agritech.connect.shared.mail.EmailNotSentException;
import lk.agritech.connect.shared.mail.EmailSender;
import lk.agritech.connect.shared.mail.MailProperties;

import org.springframework.stereotype.Service;

/** Sends the notification emails that wait (ATC-087). */
@Service
public class EmailDeliveryService {

	private final DeliveryRunner runner;

	private final DeliveryQueries deliveries;

	private final UnsubscribeService unsubscribe;

	private final AccountsApi accounts;

	private final EmailSender emails;

	private final MailProperties mail;

	EmailDeliveryService(DeliveryRunner runner, DeliveryQueries deliveries, UnsubscribeService unsubscribe,
			AccountsApi accounts, EmailSender emails, MailProperties mail) {
		this.runner = runner;
		this.deliveries = deliveries;
		this.unsubscribe = unsubscribe;
		this.accounts = accounts;
		this.emails = emails;
		this.mail = mail;
	}

	public void sendDue() {
		this.runner.sendDue(DeliveryChannel.EMAIL, this::send);
	}

	private DeliveryOutcome send(DueDelivery due, Instant now) {
		EmailRecipient recipient = this.accounts.findEmailRecipient(due.userId()).orElse(null);
		if (recipient == null) {
			return DeliveryOutcome.SKIPPED;
		}
		int sentToday = this.deliveries.countSent(DeliveryChannel.EMAIL, due.userId(), now.minus(Duration.ofDays(1)));
		if (sentToday >= DeliveryRules.MOST_PER_DAY) {
			return DeliveryOutcome.skipped(DeliveryRules.TOO_MANY);
		}
		StopLinks stop = this.unsubscribe.linksFor(due.userId());
		try {
			this.emails.sendAndWait(NotificationEmail.of(recipient, due.type(), due.params(),
					this.mail.link(due.link()), stop.page(), stop.request()));
		}
		catch (EmailNotSentException ex) {
			return DeliveryOutcome.failed(ex.getMessage());
		}
		return DeliveryOutcome.SENT;
	}

}
