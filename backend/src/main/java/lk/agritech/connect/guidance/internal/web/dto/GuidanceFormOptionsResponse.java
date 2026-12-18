package lk.agritech.connect.guidance.internal.web.dto;

import java.util.List;

/**
 * Crops to choose from in the article form (ATC-042): every crop, also those with no
 * guidance yet. Stages, topics, types and languages are fixed lists.
 */
public record GuidanceFormOptionsResponse(List<GuidanceCrop> crops) {

}
