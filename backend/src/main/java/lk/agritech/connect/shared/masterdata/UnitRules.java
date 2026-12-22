package lk.agritech.connect.shared.masterdata;

import java.math.BigDecimal;

/** Which quantities make sense in a unit. */
public final class UnitRules {

	private static final String COUNT_KIND = "COUNT";

	private UnitRules() {
	}

	/**
	 * Things that are counted, such as coconuts, are whole: there is no 1.5 pieces.
	 * @param quantity the quantity, or {@code null}
	 * @param unitKind the kind of its unit, from the units table
	 * @return whether the quantity is possible in this kind of unit
	 */
	public static boolean quantityFits(BigDecimal quantity, String unitKind) {
		return quantity == null || !COUNT_KIND.equals(unitKind) || quantity.stripTrailingZeros().scale() <= 0;
	}

}
