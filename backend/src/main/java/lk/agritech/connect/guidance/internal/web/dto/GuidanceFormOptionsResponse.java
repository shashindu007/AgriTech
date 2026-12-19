package lk.agritech.connect.guidance.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;

/**
 * Crops and districts to choose from in the article form (ATC-042, ATC-043): every crop,
 * also those with no guidance yet, and all 25 districts. Stages, topics, types and
 * languages are fixed lists.
 */
public record GuidanceFormOptionsResponse(List<GuidanceCrop> crops, List<GuidanceDistrict> districts,
		@Schema(description = "Topics whose articles always tell farmers to contact an officer "
				+ "(ATC-044).") List<GuidanceTopic> officerTopics) {

}
