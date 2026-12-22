package lk.agritech.connect.farms;

import java.math.BigDecimal;

/**
 * A plot, as other modules see it.
 *
 * @param id the plot ID
 * @param farmId the farm the plot is on
 * @param name the plot name
 * @param areaSqM the area in square metres
 * @param districtId the district of the farm
 */
public record PlotSummary(long id, long farmId, String name, BigDecimal areaSqM, short districtId) {

}
