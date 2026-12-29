package lk.agritech.connect.weather;

/** What other modules may ask the weather module. */
public interface WeatherApi {

	/**
	 * How many weather alerts farmers can see now, for today and later (ATC-096). An
	 * alert that a farmer has put away, or that a newer forecast took back, does not
	 * count.
	 */
	long countOpenAlerts();

}
