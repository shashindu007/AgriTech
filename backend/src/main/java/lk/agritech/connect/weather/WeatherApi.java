package lk.agritech.connect.weather;

/** What other modules may ask the weather module. */
public interface WeatherApi {

	/**
	 * How many weather alerts there are for today and later, one for each crop and day
	 * (ATC-096). Only crops that still grow, on plots that are in use, count. An alert
	 * that a farmer has put away, or that a newer forecast took back, does not count.
	 * <p>
	 * A farmer sees crops in one district with the same risk on the same day as one
	 * entry, so this number can be higher than the entries farmers see.
	 */
	long countOpenAlerts();

}
