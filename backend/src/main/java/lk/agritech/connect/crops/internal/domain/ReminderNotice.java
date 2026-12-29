package lk.agritech.connect.crops.internal.domain;

import java.time.Instant;
import java.util.Optional;

/** What a farmer reads about the notification of a reminder (ATC-089). */
public enum ReminderNotice {

	/** It will be sent when the work is due. */
	PLANNED,

	/** It will not be sent, because the farmer has switched reminders off. */
	SWITCHED_OFF,

	/** It was sent. */
	SENT,

	/** It was not sent, because reminders were switched off at that time. */
	NOT_SENT;

	/**
	 * @param dueAt when the work is due now
	 * @param open whether the work still has to be done
	 * @param delivery what the job did, or {@code null} when it did nothing yet
	 * @param wanted whether the farmer wants reminders now
	 * @return empty when we do not know, or when there is nothing to say
	 */
	public static Optional<ReminderNotice> of(Instant dueAt, boolean open, ReminderDelivery delivery, boolean wanted,
			Instant now) {
		if (delivery != null && delivery.dueAt().equals(dueAt)) {
			return Optional.of(delivery.sent() ? SENT : NOT_SENT);
		}
		if (!open || !dueAt.isAfter(now)) {
			return Optional.empty();
		}
		return Optional.of(wanted ? PLANNED : SWITCHED_OFF);
	}

}
