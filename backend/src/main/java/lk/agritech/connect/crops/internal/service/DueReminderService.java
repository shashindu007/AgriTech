package lk.agritech.connect.crops.internal.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.crops.internal.repository.ReminderQueries;
import lk.agritech.connect.crops.internal.repository.ReminderQueries.DueReminder;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Sends a notification for each open reminder when its time comes (ATC-085). */
@Service
public class DueReminderService {

	/**
	 * After a longer break of the server, older work is not announced any more. It is
	 * still on the reminders page, marked as late.
	 */
	static final Duration LATEST = Duration.ofDays(1);

	private static final int BATCH = 200;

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
	 */
	public void sendDue() {
		Instant now = Instant.now();
		long lastId = 0;
		List<DueReminder> batch;
		do {
			long afterId = lastId;
			batch = this.transaction.execute((status) -> {
				List<DueReminder> due = this.reminders.listDue(now.minus(LATEST), now, afterId, BATCH);
				due.forEach((reminder) -> this.notifications.send(toNotification(reminder)));
				return due;
			});
			lastId = batch.isEmpty() ? lastId : batch.getLast().id();
		}
		while (batch.size() == BATCH);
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
