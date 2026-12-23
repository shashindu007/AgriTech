package lk.agritech.connect.weather.internal.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * When a forecast is a risk for a crop (ATC-034). Only rules: no database and no clock.
 */
public final class AlertRules {

	/**
	 * Today and the next two days. A forecast further ahead is often wrong, and farmers
	 * stop reading alerts that are often wrong.
	 */
	public static final int DAYS = 3;

	private AlertRules() {
	}

	/** Whether the rule is for a crop of this kind in this stage. */
	public static boolean fits(AlertRule rule, int cropId, String cropStage) {
		return (rule.cropId() == null || rule.cropId() == cropId)
				&& (rule.cropStage() == null || rule.cropStage().equals(cropStage));
	}

	/** What the forecast of this day says about the rule. */
	public static Risk check(AlertRule rule, ForecastDay day) {
		BigDecimal value = rule.condition().valueOn(day);
		if (value == null) {
			return Risk.UNKNOWN;
		}
		return (value.compareTo(rule.threshold()) >= 0) ? Risk.YES : Risk.NO;
	}

	/** The days of the forecast that can give an alert. */
	public static List<ForecastDay> daysToCheck(List<ForecastDay> days, LocalDate today) {
		LocalDate end = today.plusDays(DAYS);
		return days.stream().filter((day) -> !day.date().isBefore(today) && day.date().isBefore(end)).toList();
	}

	/** The answer for one rule and one day. */
	public enum Risk {

		YES,

		NO,

		/** The source gave no value. This is never the same as "no risk". */
		UNKNOWN

	}

}
