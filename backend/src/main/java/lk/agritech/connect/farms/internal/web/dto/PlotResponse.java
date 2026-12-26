package lk.agritech.connect.farms.internal.web.dto;

import lk.agritech.connect.farms.internal.domain.PlotConditions;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.farms.PlotLocation;
import lk.agritech.connect.farms.internal.domain.AreaMethod;

/**
 * One of the farmer's plots in use.
 *
 * @param id the plot ID
 * @param farmId the farm the plot is on
 * @param name the plot name
 * @param areaValue the area as entered, or as calculated
 * @param areaUnitCode the unit of {@code areaValue}, for example {@code ACRE}
 * @param areaSqM the same area in square metres
 * @param areaMethod whether the farmer entered the area, or it was calculated from
 * {@code measurements} and so is an estimate (ATC-012)
 * @param measurements the length and width as entered, or null
 * @param location the exact place, or null when none is saved. Only the owner gets this.
 * @param conditions the soil and water (ATC-014); each one null when not known
 */
public record PlotResponse(long id, long farmId, String name, BigDecimal areaValue, String areaUnitCode,
		BigDecimal areaSqM, AreaMethod areaMethod, @Schema(nullable = true) Measurements measurements,
		@Schema(nullable = true) PlotLocation location, PlotConditions conditions) {

}
