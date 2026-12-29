package lk.agritech.connect.inputshop.internal.web.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lk.agritech.connect.shared.geo.SriLanka;

/**
 * Where the shop is on the map (ATC-077). Both numbers are needed.
 *
 * @param latitude 5.8 to 9.95 degrees north
 * @param longitude 79.4 to 82 degrees east
 */
public record ShopPoint(
		@NotNull(message = SriLanka.LATITUDE) @DecimalMin(value = SriLanka.SOUTH,
				message = SriLanka.LATITUDE) @DecimalMax(value = SriLanka.NORTH,
						message = SriLanka.LATITUDE) BigDecimal latitude,
		@NotNull(message = SriLanka.LONGITUDE) @DecimalMin(value = SriLanka.WEST,
				message = SriLanka.LONGITUDE) @DecimalMax(value = SriLanka.EAST,
						message = SriLanka.LONGITUDE) BigDecimal longitude) {

}
