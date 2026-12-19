package lk.agritech.connect.farms.internal.web.dto;

import java.math.BigDecimal;

/**
 * One of the farmer's plots in use.
 *
 * @param id the plot ID
 * @param farmId the farm the plot is on
 * @param name the plot name
 * @param areaValue the area as entered
 * @param areaUnitCode the unit of {@code areaValue}, for example {@code ACRE}
 * @param areaSqM the same area in square metres
 */
public record PlotResponse(long id, long farmId, String name, BigDecimal areaValue, String areaUnitCode,
		BigDecimal areaSqM) {

}
