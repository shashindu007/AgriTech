package lk.agritech.connect.guidance.internal.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import lk.agritech.connect.shared.error.InvalidField;

/**
 * When an announcement is shown, and which days are accepted (ATC-095). Days are calendar
 * days in Sri Lanka.
 */
public final class AnnouncementRules {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	/** A longer one is almost surely a typing mistake in the year. */
	private static final int LONGEST_YEARS = 1;

	private AnnouncementRules() {
	}

	public static LocalDate dayOf(Instant moment) {
		return LocalDate.ofInstant(moment, SRI_LANKA);
	}

	/**
	 * @param ended whether an administrator ended it early
	 */
	public static AnnouncementState state(LocalDate startsOn, LocalDate endsOn, boolean ended, LocalDate today) {
		if (ended || endsOn.isBefore(today)) {
			return AnnouncementState.OVER;
		}
		return startsOn.isAfter(today) ? AnnouncementState.PLANNED : AnnouncementState.SHOWN;
	}

	/**
	 * What is wrong with the days of a new or corrected announcement. Empty when fine.
	 * @param savedStart the first day before a correction, which may be past, or null for
	 * a new one
	 */
	public static List<InvalidField> checkDays(LocalDate startsOn, LocalDate endsOn, LocalDate savedStart,
			LocalDate today) {
		List<InvalidField> invalid = new ArrayList<>();
		if (startsOn.isBefore(today) && !startsOn.equals(savedStart)) {
			invalid.add(new InvalidField("startsOn", "The first day must be today or later."));
		}
		if (endsOn.isBefore(startsOn)) {
			invalid.add(new InvalidField("endsOn", "The last day cannot be before the first day."));
		}
		else if (endsOn.isBefore(today)) {
			invalid.add(new InvalidField("endsOn", "The last day must be today or later."));
		}
		else if (endsOn.isAfter(startsOn.plusYears(LONGEST_YEARS))) {
			invalid.add(new InvalidField("endsOn", "The last day can be at most one year after the first day."));
		}
		return invalid;
	}

}
