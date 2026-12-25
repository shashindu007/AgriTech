package lk.agritech.connect.farms;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The exact place of a plot (ATC-011), in degrees with 6 decimals (about 10 cm).
 * <p>
 * This is private data of the farmer: never send it to another user and never write it to
 * a log.
 *
 * @param latitude north of the equator
 * @param longitude east of Greenwich
 */
public record PlotLocation(BigDecimal latitude, BigDecimal longitude) {

	/** Rounds to 6 decimals, more than any phone can measure. */
	public static PlotLocation of(BigDecimal latitude, BigDecimal longitude) {
		return new PlotLocation(latitude.setScale(6, RoundingMode.HALF_UP),
				longitude.setScale(6, RoundingMode.HALF_UP));
	}

	/** Never print the place, for example in a log line. */
	@Override
	public String toString() {
		return "PlotLocation[****]";
	}

}
