package lk.agritech.connect.farms.internal.web.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lk.agritech.connect.shared.geo.SriLanka;

/**
 * The place of a plot, picked on the map or typed (ATC-011). Both numbers are needed. The
 * limits are a box around Sri Lanka and its islands, which also catches latitude and
 * longitude in the wrong order.
 *
 * @param latitude 5.8 to 9.95 degrees north
 * @param longitude 79.4 to 82 degrees east
 */
public record SaveLocation(
		@NotNull(message = SriLanka.LATITUDE) @DecimalMin(value = SriLanka.SOUTH,
				message = SriLanka.LATITUDE) @DecimalMax(value = SriLanka.NORTH,
						message = SriLanka.LATITUDE) BigDecimal latitude,
		@NotNull(message = SriLanka.LONGITUDE) @DecimalMin(value = SriLanka.WEST,
				message = SriLanka.LONGITUDE) @DecimalMax(value = SriLanka.EAST,
						message = SriLanka.LONGITUDE) BigDecimal longitude) {

	/** Never print the place, for example in a log line. */
	@Override
	public String toString() {
		return "SaveLocation[****]";
	}

}
