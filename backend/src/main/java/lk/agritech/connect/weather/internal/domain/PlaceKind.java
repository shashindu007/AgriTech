package lk.agritech.connect.weather.internal.domain;

/** Which kind of place a forecast is for (ATC-031). */
public enum PlaceKind {

	/** The main town of a district, also for a plot when its farm has no place. */
	DISTRICT_TOWN,

	/** The plot's own place. */
	PLOT,

	/** The place of another plot on the same farm. */
	FARM_PLOT,

	/** A point the user chose on the map. It is not saved for the user. */
	MAP_POINT

}
