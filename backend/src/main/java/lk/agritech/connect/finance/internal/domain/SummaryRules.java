package lk.agritech.connect.finance.internal.domain;

import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.shared.error.InvalidField;

/** Which days a money summary can be asked for (ATC-030). */
public final class SummaryRules {

	/** Enough for several seasons, and the page stays short enough to print. */
	private static final int MOST_YEARS = 5;

	/** Other years are typing mistakes, and some do not fit in the database. */
	private static final int FIRST_YEAR = 2000;

	private static final int LAST_YEAR = 2100;

	private SummaryRules() {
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
		if (!to.isBefore(from.plusYears(MOST_YEARS))) {
			return List.of(new InvalidField("to", "Choose at most 5 years."));
		}
		return List.of();
	}

	private static boolean isNear(LocalDate day) {
		return day.getYear() >= FIRST_YEAR && day.getYear() <= LAST_YEAR;
	}

}
