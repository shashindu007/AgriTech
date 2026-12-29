package lk.agritech.connect.shared.geo;

/**
 * A box around Sri Lanka and its islands, in degrees. A place outside it is a mistake,
 * for example latitude and longitude in the wrong order. The website has the same numbers
 * in {@code lib/coordinates.ts}.
 */
public final class SriLanka {

	public static final String SOUTH = "5.8";

	public static final String NORTH = "9.95";

	public static final String WEST = "79.4";

	public static final String EAST = "82";

	public static final String LATITUDE = "Enter a latitude in Sri Lanka, from 5.8 to 9.95.";

	public static final String LONGITUDE = "Enter a longitude in Sri Lanka, from 79.4 to 82.";

	private SriLanka() {
	}

}
