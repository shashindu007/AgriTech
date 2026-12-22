package lk.agritech.connect.weather.internal.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The point a forecast is for.
 */
public record WeatherPoint(BigDecimal latitude, BigDecimal longitude) {

	/**
	 * Latitude and longitude rounded to 0.1 (about 11 km), for example {@code 7.3,80.6}.
	 * Only a name for the saved forecast: never ask the source for the rounded point,
	 * because in the hills it can lie much higher or lower than the real one.
	 */
	public String gridKey() {
		return rounded(this.latitude) + "," + rounded(this.longitude);
	}

	private static String rounded(BigDecimal degrees) {
		return degrees.setScale(1, RoundingMode.HALF_UP).toPlainString();
	}

}
