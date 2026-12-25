package lk.agritech.connect.farms.internal.domain;

/** How the area of a plot was found (ATC-012). */
public enum AreaMethod {

	/** The farmer typed the area. */
	ENTERED,

	/** Calculated from a length and a width, so it is an estimate. */
	LENGTH_WIDTH

}
