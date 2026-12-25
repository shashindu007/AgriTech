package lk.agritech.connect.crops.internal.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import lk.agritech.connect.shared.error.InvalidField;

/** Which reminders a farmer can save (ATC-036). */
public final class ReminderRules {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	/** A later time is almost surely a typing mistake in the year. */
	private static final Duration FURTHEST = Duration.ofDays(2 * 365L);

	/** The same for the last day of the repeats. Also keeps the year at 4 digits. */
	private static final int FURTHEST_LAST_DAY = 10 * 365;

	private ReminderRules() {
	}

	/** The calendar day of a moment in Sri Lanka. */
	public static LocalDate dayOf(Instant moment) {
		return LocalDate.ofInstant(moment, SRI_LANKA);
	}

	/** The moment a day starts in Sri Lanka. */
	public static Instant startOf(LocalDate day) {
		return day.atStartOfDay(SRI_LANKA).toInstant();
	}

	/** What is wrong with the task and its place. Empty when fine. */
	public static List<InvalidField> checkTask(ReminderType type, String title, Long cropCycleId, Long plotId) {
		List<InvalidField> invalid = new ArrayList<>();
		if (type == ReminderType.OTHER && title == null) {
			invalid.add(new InvalidField("title", "Write what the work is."));
		}
		if (cropCycleId != null && plotId != null) {
			invalid.add(new InvalidField("plotId", "Choose a crop or a plot, not both."));
		}
		else if (type != ReminderType.OTHER && cropCycleId == null && plotId == null) {
			invalid.add(new InvalidField("plotId", "Choose the crop or plot."));
		}
		return invalid;
	}

	/**
	 * What is wrong with the time and the repeats. Empty when fine.
	 * @param savedDueAt the time before a change, or null for a new reminder: a late
	 * reminder may keep its time when something else is changed
	 */
	public static List<InvalidField> checkTimes(Instant dueAt, Instant savedDueAt, Integer everyDays, LocalDate until,
			Instant now) {
		List<InvalidField> invalid = new ArrayList<>();
		if (!dueAt.equals(savedDueAt)) {
			if (!dueAt.isAfter(now)) {
				invalid.add(new InvalidField("dueAt", "Choose a time in the future."));
			}
			else if (dueAt.isAfter(now.plus(FURTHEST))) {
				invalid.add(new InvalidField("dueAt", "Choose a time in the next 2 years."));
			}
		}
		if (until != null && everyDays == null) {
			invalid.add(new InvalidField("repeatUntil", "Leave out the last day when the reminder does not repeat."));
		}
		else if (until != null && until.isBefore(dayOf(dueAt))) {
			invalid.add(new InvalidField("repeatUntil", "The last day cannot be before the reminder."));
		}
		else if (until != null && until.isAfter(dayOf(now).plusDays(FURTHEST_LAST_DAY))) {
			invalid.add(new InvalidField("repeatUntil", "Choose a last day in the next 10 years."));
		}
		return invalid;
	}

}
