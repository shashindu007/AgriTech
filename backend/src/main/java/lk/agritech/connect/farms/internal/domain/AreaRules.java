package lk.agritech.connect.farms.internal.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Plot areas. Every area is also kept in square metres, so areas in acres, perches and
 * hectares can be compared and added up. The factors come from the {@code units} table (1
 * acre = 4,046.86 sq m, 1 perch = 25.292875 sq m, so 1 acre = 160 perches).
 */
public final class AreaRules {

	/** Only units of this kind can measure land. */
	public static final String AREA_KIND = "AREA";

	/** The most decimals an area is saved with, in the unit the farmer chose. */
	private static final int AREA_DECIMALS = 3;

	private AreaRules() {
	}

	/**
	 * @param value the area as entered, above 0
	 * @param toSquareMetres the factor of its unit ({@code units.to_base_factor})
	 * @return the area in square metres, rounded to 2 decimals
	 */
	public static BigDecimal toSquareMetres(BigDecimal value, BigDecimal toSquareMetres) {
		return value.multiply(toSquareMetres).setScale(2, RoundingMode.HALF_UP);
	}

	/**
	 * The area of a plot that is about a rectangle (ATC-012): length × width.
	 * @param unit the unit of both
	 * @return the area in square metres, rounded to 2 decimals
	 */
	public static BigDecimal toSquareMetres(BigDecimal length, BigDecimal width, LengthUnit unit) {
		return length.multiply(unit.metres()).multiply(width.multiply(unit.metres())).setScale(2, RoundingMode.HALF_UP);
	}

	/**
	 * The other way round, to show a calculated area in the unit the farmer chose.
	 * @param toSquareMetres the factor of that unit ({@code units.to_base_factor})
	 * @return the area in that unit, rounded to 3 decimals; 0 when the unit is far too
	 * large for it
	 */
	public static BigDecimal fromSquareMetres(BigDecimal squareMetres, BigDecimal toSquareMetres) {
		return squareMetres.divide(toSquareMetres, AREA_DECIMALS, RoundingMode.HALF_UP);
	}

}
