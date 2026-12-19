package lk.agritech.connect.guidance.internal.web.dto;

import java.util.List;

/**
 * One page of the administrators' guidance list (ATC-042), newest change first.
 *
 * @param page the page number, from 0
 */
public record AdminGuidanceListResponse(List<AdminGuidanceSummary> items, int page, int size, long totalItems,
		int totalPages) {

}
