package lk.agritech.connect.guidance.internal.web.dto;

import java.util.List;

/**
 * Crops and districts to choose from in the article form (ATC-042, ATC-043): every crop,
 * also those with no guidance yet, and all 25 districts. Stages, topics, types and
 * languages are fixed lists.
 */
public record GuidanceFormOptionsResponse(List<GuidanceCrop> crops, List<GuidanceDistrict> districts) {

}
