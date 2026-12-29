package lk.agritech.connect.weather.internal.web.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * A place chosen on the map (ATC-031), with the same limits as the place of a plot
 * (ATC-011). It may be somebody's field, so it is private.
 *
 * @param latitude 5.8 to 9.95 degrees north
 * @param longitude 79.4 to 82 degrees east
 */
public record MapPointRequest(
		@NotNull(message = LATITUDE) @DecimalMin(value = "5.8", message = LATITUDE) @DecimalMax(value = "9.95",
				message = LATITUDE) BigDecimal latitude,
		@NotNull(message = LONGITUDE) @DecimalMin(value = "79.4", message = LONGITUDE) @DecimalMax(value = "82",
				message = LONGITUDE) BigDecimal longitude) {

	static final String LATITUDE = "Enter a latitude in Sri Lanka, from 5.8 to 9.95.";

	static final String LONGITUDE = "Enter a longitude in Sri Lanka, from 79.4 to 82.";

	/** Never print the place, for example in a log line. */
	@Override
	public String toString() {
		return "MapPointRequest[****]";
	}

}
