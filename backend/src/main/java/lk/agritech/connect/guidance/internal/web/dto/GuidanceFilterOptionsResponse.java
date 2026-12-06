package lk.agritech.connect.guidance.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Crops that have published guidance, for the crop filter. Stages and topics are fixed
 * lists in the API types.
 */
@Schema(description = "Crops that have published guidance, for the crop filter.")
public record GuidanceFilterOptionsResponse(List<GuidanceCrop> crops) {

}
