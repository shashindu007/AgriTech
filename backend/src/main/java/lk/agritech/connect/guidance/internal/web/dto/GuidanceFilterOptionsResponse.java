package lk.agritech.connect.guidance.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Crops and districts that have published guidance, for the crop and district filters
 * (ATC-039, ATC-043). Stages and topics are fixed lists in the API types.
 */
@Schema(description = "Crops and districts that have published guidance, for the filters.")
public record GuidanceFilterOptionsResponse(List<GuidanceCrop> crops, List<GuidanceDistrict> districts) {

}
