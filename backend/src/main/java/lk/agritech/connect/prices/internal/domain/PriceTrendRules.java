package lk.agritech.connect.prices.internal.domain;

/**
 * The rules of the price trend chart (ATC-049), in one place so the server and the tests
 * agree on them. The screen only shows what the server decided.
 * <ul>
 * <li>A chart appears only when enough verified history exists: at least
 * {@link #MINIMUM_POINTS} report dates with an average price.</li>
 * <li>Missing periods are not invented: no price is ever filled in, and the line is
 * broken where reports are missing for longer than the source's own schedule allows
 * ({@link #maxDaysBetweenReports}).</li>
 * </ul>
 */
public final class PriceTrendRules {

	/** Report dates with an average price that a chart needs. */
	public static final int MINIMUM_POINTS = 3;

	/** Days shown when the user did not choose a "from" date. */
	public static final int DEFAULT_DAYS = 180;

	/** At most one year on one chart, so it stays readable and the query stays small. */
	public static final int MAXIMUM_DAYS = 366;

	private PriceTrendRules() {
	}

	/**
	 * The longest normal wait between two reports of a source. A longer wait is a missing
	 * period, and the chart breaks the line there instead of drawing across it.
	 * <ul>
	 * <li>Daily: 4 days, so a weekend or a holiday is not a gap.</li>
	 * <li>Weekly: 10 days, so a report that comes a few days late is not a gap.</li>
	 * <li>Monthly: 45 days.</li>
	 * <li>No fixed schedule (a report typed in by an administrator): 31 days.</li>
	 * </ul>
	 */
	public static int maxDaysBetweenReports(UpdateFrequency frequency) {
		if (frequency == null) {
			return 31;
		}
		return switch (frequency) {
			case DAILY -> 4;
			case WEEKLY -> 10;
			case MONTHLY -> 45;
		};
	}

}
