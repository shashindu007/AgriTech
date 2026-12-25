package lk.agritech.connect.weather.internal.domain;

import java.time.Duration;
import java.time.Instant;

/** Whether the saved forecast of a district is as new as it should be (ATC-094). */
public enum ForecastState {

	/** The forecast is refreshed as planned. */
	OK,

	/** Crops grow there, but the forecast was not refreshed for too long. */
	LATE,

	/** Crops grow there, but no forecast is saved. */
	NO_DATA,

	/** No crop grows there now, so nothing refreshes the forecast. That is no problem. */
	NOT_IN_USE;

	/**
	 * A forecast is reused for 3 hours and the job runs every hour, so about 4 hours is
	 * normal. Two more hours leave time for a short failure.
	 */
	static final Duration LATE_AFTER = Duration.ofHours(6);

	/**
	 * @param fetchedAt when the newest forecast was fetched, or null when there is none
	 * @param inUse whether a crop grows in the district now
	 */
	public static ForecastState of(Instant fetchedAt, boolean inUse, Instant now) {
		if (!inUse) {
			return NOT_IN_USE;
		}
		if (fetchedAt == null) {
			return NO_DATA;
		}
		return now.isAfter(fetchedAt.plus(LATE_AFTER)) ? LATE : OK;
	}

}
