package lk.agritech.connect.crops.internal.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.crops.internal.domain.ReminderDelivery;
import lk.agritech.connect.crops.internal.repository.ReminderQueries;
import lk.agritech.connect.crops.internal.repository.ReminderQueries.DueReminder;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.notifications.SendResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends a notification for each open reminder when its time comes (ATC-085), and keeps
 * what happened, so the farmer can see it (ATC-089).
 */
@Service
public class DueReminderService {

	/**
	 * After a longer break of the server, older work is not announced any more. It is
	 * still on the reminders page, marked as late.
	 */
	static final Duration LATEST = Duration.ofDays(1);

	private static final int BATCH = 200;

	private static final Logger log = LoggerFactory.getLogger(DueReminderService.class);

	private final ReminderQueries reminders;

	private final NotificationsApi notifications;

	private final TransactionTemplate transaction;

	DueReminderService(ReminderQueries reminders, NotificationsApi notifications,
			PlatformTransactionManager transactionManager) {
		this.reminders = reminders;
		this.notifications = notifications;
		this.transaction = new TransactionTemplate(transactionManager);
	}

	/**
	 * Safe to run again: the same reminder at the same time is announced once. A farmer
	 * who moves the reminder to another time gets a new notification then.
	 * <p>
	 * Each reminder has its own transaction, so one that fails does not stop the others.
	 * @throws IllegalStateException at the end when some failed, so the job runs again
	 * and sends only those
	 */
	public void sendDue() {
		Instant now = Instant.now();
		long lastId = 0;
		int failed = 0;
		RuntimeException lastProblem = null;
		List<Long> batch;
		do {
			batch = this.reminders.listDue(now.minus(LATEST), now, lastId, BATCH);
			for (long id : batch) {
				try {
					this.transaction.executeWithoutResult((status) -> send(id, now));
				}
				catch (RuntimeException ex) {
					log.warn("Reminder {} was not sent", id, ex);
					failed++;
					lastProblem = ex;
				}
				lastId = id;
			}
		}
		while (batch.size() == BATCH);
		if (failed > 0) {
			throw new IllegalStateException(failed + " of the due reminders could not be sent", lastProblem);
		}
	}

	/** Does nothing when the farmer finished or moved the work a moment ago. */
	private void send(long reminderId, Instant now) {
		this.reminders.lockDue(reminderId, now.minus(LATEST), now).ifPresent((reminder) -> {
			SendResult result = this.notifications.send(toNotification(reminder));
			this.reminders.saveDelivery(reminderId,
					new ReminderDelivery(reminder.dueAt(), Instant.now(), result != SendResult.SWITCHED_OFF));
		});
	}

	private static NewNotification toNotification(DueReminder reminder) {
		Map<String, String> params = new HashMap<>();
		params.put("work", reminder.type().name());
		params.put("dueAt", reminder.dueAt().toString());
		putIfKnown(params, "title", reminder.title());
		if (reminder.crop() != null) {
			putIfKnown(params, "cropEn", reminder.crop().nameEn());
			putIfKnown(params, "cropSi", reminder.crop().nameSi());
			putIfKnown(params, "cropTa", reminder.crop().nameTa());
		}
		return new NewNotification(reminder.farmerId(), NotificationType.CROP_REMINDER, params,
				"/farm/reminders?reminder=" + reminder.id(),
				"reminder:" + reminder.id() + ":" + reminder.dueAt().getEpochSecond());
	}

	private static void putIfKnown(Map<String, String> params, String name, String value) {
		if (value != null) {
			params.put(name, value);
		}
	}

}
