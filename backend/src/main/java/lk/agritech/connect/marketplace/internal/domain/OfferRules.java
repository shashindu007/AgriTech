package lk.agritech.connect.marketplace.internal.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/** The total and the last day of an offer (ATC-063). */
public final class OfferRules {

	/** An offer stays open for this many days after today at most. */
	public static final int MAX_DAYS = 30;

	/** The largest amount that fits the database type numeric(12,2). */
	private static final BigDecimal MAX_TOTAL = new BigDecimal("9999999999.99");

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private static final LocalTime LAST_SECOND = LocalTime.of(23, 59, 59);

	private OfferRules() {
	}

	/** Price × quantity in rupees, rounded to cents. */
	public static BigDecimal total(BigDecimal pricePerUnit, BigDecimal quantity) {
		return pricePerUnit.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
	}

	/**
	 * @return whether the total is at least one cent and fits the database
	 */
	public static boolean totalFits(BigDecimal total) {
		return total.signum() > 0 && total.compareTo(MAX_TOTAL) <= 0;
	}

	/**
	 * @param now the current time; what counts is the day in Sri Lanka
	 * @return whether the last day is today or later, and not too far away
	 */
	public static boolean lastDayFits(LocalDate lastDay, Instant now) {
		LocalDate today = LocalDate.ofInstant(now, SRI_LANKA);
		return !lastDay.isBefore(today) && !lastDay.isAfter(today.plusDays(MAX_DAYS));
	}

	/** The offer is open for the whole last day in Sri Lanka. */
	public static Instant endOf(LocalDate lastDay) {
		return lastDay.atTime(LAST_SECOND).atZone(SRI_LANKA).toInstant();
	}

	/** When the offers end that have today in Sri Lanka as their last day (ATC-067). */
	public static Instant endOfToday(Instant now) {
		return endOf(LocalDate.ofInstant(now, SRI_LANKA));
	}

}
