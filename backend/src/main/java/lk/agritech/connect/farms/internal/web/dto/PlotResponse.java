package lk.agritech.connect.farms.internal.web.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.farms.PlotLocation;

/**
 * One of the farmer's plots in use.
 *
 * @param id the plot ID
 * @param farmId the farm the plot is on
 * @param name the plot name
 * @param areaValue the area as entered
 * @param areaUnitCode the unit of {@code areaValue}, for example {@code ACRE}
 * @param areaSqM the same area in square metres
 * @param location the exact place, or null when none is saved. Only the owner gets this.
 */
public record PlotResponse(long id, long farmId, String name, BigDecimal areaValue, String areaUnitCode,
		BigDecimal areaSqM, @Schema(nullable = true) PlotLocation location) {

}
