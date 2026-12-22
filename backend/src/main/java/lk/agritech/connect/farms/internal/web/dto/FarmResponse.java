package lk.agritech.connect.farms.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One of the farmer's farms.
 *
 * @param id the farm ID
 * @param name the farm name
 * @param districtId the district, from the district list
 * @param village the village or area, or null
 * @param plotCount how many plots in use the farm has
 */
public record FarmResponse(long id, String name, short districtId, @Schema(nullable = true) String village,
		int plotCount) {

}
