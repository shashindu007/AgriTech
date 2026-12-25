package lk.agritech.connect.farms.internal.domain;

import java.math.BigDecimal;

/** The units for the length and width of a plot (ATC-012). */
public enum LengthUnit {

	METRE("1"),

	/** Exactly 0.3048 m, by definition. */
	FOOT("0.3048");

	private final BigDecimal metres;

	LengthUnit(String metres) {
		this.metres = new BigDecimal(metres);
	}

	/** How many metres one of this unit is. */
	public BigDecimal metres() {
		return this.metres;
	}

}
