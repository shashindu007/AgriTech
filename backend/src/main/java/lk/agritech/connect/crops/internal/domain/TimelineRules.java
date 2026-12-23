package lk.agritech.connect.crops.internal.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import lk.agritech.connect.shared.error.InvalidField;

/** Which days of the farm calendar can be asked for (ATC-024). */
public final class TimelineRules {

	/** Three months and a bit: a calendar shows one or two at a time. */
	private static final int MOST_DAYS = 100;

	/** Other years are typing mistakes, and some do not fit in the database. */
	private static final int FIRST_YEAR = 2000;

	private static final int LAST_YEAR = 2100;

	private TimelineRules() {
	}

	/** What is wrong with the first and last day. Empty when fine. */
	public static List<InvalidField> checkDays(LocalDate from, LocalDate to) {
		if (!isNear(from)) {
			return List.of(new InvalidField("from", "Choose a year from 2000 to 2100."));
		}
		if (!isNear(to)) {
			return List.of(new InvalidField("to", "Choose a year from 2000 to 2100."));
		}
		if (to.isBefore(from)) {
			return List.of(new InvalidField("to", "The last day cannot be before the first day."));
		}
		if (ChronoUnit.DAYS.between(from, to) >= MOST_DAYS) {
			return List.of(new InvalidField("to", "Choose at most 100 days."));
		}
		return List.of();
	}

	/**
	 * Whether a date of the crop's plan belongs in the calendar. A finished crop has no
	 * plans any more, so only its past dates stay.
	 */
	public static boolean showsPlannedDate(LocalDate date, CycleStatus status, LocalDate today) {
		return status == CycleStatus.ACTIVE || date.isBefore(today);
	}

	private static boolean isNear(LocalDate day) {
		return day.getYear() >= FIRST_YEAR && day.getYear() <= LAST_YEAR;
	}

}
