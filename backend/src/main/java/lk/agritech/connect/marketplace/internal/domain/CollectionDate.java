package lk.agritech.connect.marketplace.internal.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** The day on which the buyer collects the produce (ATC-070). */
public final class CollectionDate {

	/** Long enough for planned produce that is still growing. */
	public static final int MAX_DAYS = 365;

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private CollectionDate() {
	}

	/**
	 * @param now the current time; what counts is the day in Sri Lanka
	 * @return whether the date is today or later, and not too far away
	 */
	public static boolean fits(LocalDate date, Instant now) {
		return !isOver(date, now) && !date.isAfter(LocalDate.ofInstant(now, SRI_LANKA).plusDays(MAX_DAYS));
	}

	public static boolean isOver(LocalDate date, Instant now) {
		return date.isBefore(LocalDate.ofInstant(now, SRI_LANKA));
	}

}
