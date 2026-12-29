package lk.agritech.connect.notifications.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.accounts.EmailRecipient;
import lk.agritech.connect.notifications.internal.domain.DeliveryRules;
import lk.agritech.connect.notifications.internal.domain.DeliveryStatus;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries.DueEmail;
import lk.agritech.connect.notifications.internal.service.UnsubscribeService.StopLinks;
import lk.agritech.connect.shared.mail.EmailNotSentException;
import lk.agritech.connect.shared.mail.EmailSender;
import lk.agritech.connect.shared.mail.MailProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Sends the emails that wait (ATC-087). Each one is taken, sent and marked in three
 * steps, without a transaction around the email server: a slow server never holds a
 * database connection. When the app stops between sending and marking, the email goes out
 * twice; it is never lost.
 */
@Service
public class EmailDeliveryService {

	/** One run never takes longer than a few minutes, also with a slow server. */
	private static final int MOST_PER_RUN = 100;

	/** After some failures in a row the server has a problem, not the emails. */
	private static final int MOST_FAILURES_IN_A_ROW = 3;

	/** Far longer than one email can take, so nobody else sends it meanwhile. */
	private static final Duration LEASE = Duration.ofMinutes(10);

	private static final Logger log = LoggerFactory.getLogger(EmailDeliveryService.class);

	private final DeliveryQueries deliveries;

	private final PreferenceService preferences;

	private final UnsubscribeService unsubscribe;

	private final AccountsApi accounts;

	private final EmailSender emails;

	private final MailProperties mail;

	private final Clock clock;

	@Autowired
	EmailDeliveryService(DeliveryQueries deliveries, PreferenceService preferences, UnsubscribeService unsubscribe,
			AccountsApi accounts, EmailSender emails, MailProperties mail) {
		this(deliveries, preferences, unsubscribe, accounts, emails, mail, Clock.systemUTC());
	}

	EmailDeliveryService(DeliveryQueries deliveries, PreferenceService preferences, UnsubscribeService unsubscribe,
			AccountsApi accounts, EmailSender emails, MailProperties mail, Clock clock) {
		this.deliveries = deliveries;
		this.preferences = preferences;
		this.unsubscribe = unsubscribe;
		this.accounts = accounts;
		this.emails = emails;
		this.mail = mail;
		this.clock = clock;
	}

	/** Sends what is due now. What fails is tried again by a later run. */
	public void sendDue() {
		int failures = 0;
		for (int i = 0; i < MOST_PER_RUN && failures < MOST_FAILURES_IN_A_ROW; i++) {
			Instant now = this.clock.instant();
			Optional<DueEmail> next = this.deliveries.claim(now, now.plus(LEASE));
			if (next.isEmpty()) {
				return;
			}
			failures = deliver(next.get(), now) ? 0 : failures + 1;
		}
	}

	/**
	 * @return false when the email server did not take it
	 */
	private boolean deliver(DueEmail due, Instant now) {
		// The user may have changed their mind since the news was saved
		EmailRecipient recipient = isStillWanted(due, now) ? this.accounts.findEmailRecipient(due.userId()).orElse(null)
				: null;
		if (recipient == null) {
			this.deliveries.finish(due.id(), DeliveryStatus.SKIPPED, null);
			return true;
		}
		if (this.deliveries.countSent(due.userId(), now.minus(Duration.ofDays(1))) >= DeliveryRules.MOST_PER_DAY) {
			this.deliveries.finish(due.id(), DeliveryStatus.SKIPPED, DeliveryRules.TOO_MANY);
			return true;
		}
		try {
			StopLinks stop = this.unsubscribe.linksFor(due.userId());
			this.emails.sendAndWait(NotificationEmail.of(recipient, due.type(), due.params(),
					this.mail.link(due.link()), stop.page(), stop.request()));
		}
		catch (EmailNotSentException ex) {
			failed(due, ex.getMessage());
			return false;
		}
		this.deliveries.finish(due.id(), DeliveryStatus.SENT, null);
		return true;
	}

	private boolean isStillWanted(DueEmail due, Instant now) {
		return due.createdAt().plus(DeliveryRules.MOST_AGE).isAfter(now)
				&& this.preferences.wantsEmail(due.userId(), due.type());
	}

	private void failed(DueEmail due, String problem) {
		Optional<Duration> wait = DeliveryRules.waitAfter(due.attempts());
		if (wait.isPresent()) {
			this.deliveries.tryAgain(due.id(), this.clock.instant().plus(wait.get()), problem);
			log.info("Email {} was not sent ({}), attempt {}; it is tried again in {}", due.id(), problem,
					due.attempts(), wait.get());
		}
		else {
			this.deliveries.finish(due.id(), DeliveryStatus.FAILED, problem);
			log.warn("Email {} was not sent ({}) after {} attempts; we stop", due.id(), problem, due.attempts());
		}
	}

}
