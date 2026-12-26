package lk.agritech.connect.farms.internal.domain;

/**
 * A part of a plot that its history (ATC-015) records a change of. Saved as text in
 * {@code plot_changes.field}: never rename a value.
 */
public enum PlotField {

	NAME,

	/** The area with its unit, for example {@code 2.5 ACRE}. */
	AREA,

	/** {@code ENTERED} or {@code LENGTH_WIDTH}. */
	AREA_METHOD,

	/** {@code SET} when a place is saved. Never the coordinates: the place is private. */
	LOCATION,

	SOIL_TYPE,

	IRRIGATION,

	WATER_SOURCE

}
