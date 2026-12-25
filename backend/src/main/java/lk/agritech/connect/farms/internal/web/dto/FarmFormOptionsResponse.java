package lk.agritech.connect.farms.internal.web.dto;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The lists the farm and plot forms offer (ATC-010). A deactivated item ({@code active}
 * is false) is still listed, so old records can show its name, but forms must not offer
 * it for new records.
 *
 * @param districts all 25 districts, in the official order
 * @param areaUnits the units that measure land
 */
public record FarmFormOptionsResponse(List<District> districts, List<AreaUnit> areaUnits) {

	/** {@code nameTa} is null until the Tamil name is checked. */
	public record District(short id, String nameEn, String nameSi, @Schema(nullable = true) String nameTa,
			boolean active) {

	}

	/**
	 * {@code nameTa} is null until the Tamil name is checked.
	 *
	 * @param toSquareMetres how many square metres one of this unit is
	 */
	public record AreaUnit(String code, String nameEn, String nameSi, @Schema(nullable = true) String nameTa,
			BigDecimal toSquareMetres, boolean active) {

	}

}
