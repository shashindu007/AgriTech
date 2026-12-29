package lk.agritech.connect.weather.internal.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The point a forecast is for.
 */
public record WeatherPoint(BigDecimal latitude, BigDecimal longitude) {

	/**
	 * A point near a private place, such as a plot (ATC-031). Rounded to 3 decimals
	 * (about 100 m): close enough for the weather, and the exact place never reaches the
	 * source or the saved forecasts, which are not kept per farmer.
	 */
	public static WeatherPoint near(BigDecimal latitude, BigDecimal longitude) {
		return new WeatherPoint(latitude.setScale(3, RoundingMode.HALF_UP),
				longitude.setScale(3, RoundingMode.HALF_UP));
	}

	/**
	 * Latitude and longitude rounded to 0.01 (about 1 km), for example
	 * {@code 7.29,80.63}. Places in one square share a forecast. Not larger: in the hills
	 * the temperature inside 11 km differs by several degrees (docs/weather.md).
	 * <p>
	 * Only a name for the saved forecast: never ask the source for this point.
	 */
	public String gridKey() {
		return rounded(this.latitude) + "," + rounded(this.longitude);
	}

	private static String rounded(BigDecimal degrees) {
		return degrees.setScale(2, RoundingMode.HALF_UP).toPlainString();
	}

}
