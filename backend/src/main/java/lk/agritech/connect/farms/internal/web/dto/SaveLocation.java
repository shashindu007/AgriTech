package lk.agritech.connect.farms.internal.web.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * The place of a plot, picked on the map or typed (ATC-011). Both numbers are needed. The
 * limits are a box around Sri Lanka and its islands, which also catches latitude and
 * longitude in the wrong order.
 *
 * @param latitude 5.8 to 9.95 degrees north
 * @param longitude 79.4 to 82 degrees east
 */
public record SaveLocation(
		@NotNull(message = LATITUDE) @DecimalMin(value = "5.8", message = LATITUDE) @DecimalMax(value = "9.95",
				message = LATITUDE) BigDecimal latitude,
		@NotNull(message = LONGITUDE) @DecimalMin(value = "79.4", message = LONGITUDE) @DecimalMax(value = "82",
				message = LONGITUDE) BigDecimal longitude) {

	static final String LATITUDE = "Enter a latitude in Sri Lanka, from 5.8 to 9.95.";

	static final String LONGITUDE = "Enter a longitude in Sri Lanka, from 79.4 to 82.";

	/** Never print the place, for example in a log line. */
	@Override
	public String toString() {
		return "SaveLocation[****]";
	}

}
