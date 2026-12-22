package lk.agritech.connect.farms.internal.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Plot areas. Every area is also kept in square metres, so areas in acres, perches and
 * hectares can be compared and added up. The factors come from the {@code units} table (1
 * acre = 4,046.86 sq m, 1 perch = 25.29 sq m).
 */
public final class AreaRules {

	/** Only units of this kind can measure land. */
	public static final String AREA_KIND = "AREA";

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

}
