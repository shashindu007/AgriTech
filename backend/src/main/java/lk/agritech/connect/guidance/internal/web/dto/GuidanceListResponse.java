package lk.agritech.connect.guidance.internal.web.dto;

import java.util.List;

/** One page of published guidance. */
public record GuidanceListResponse(List<GuidanceArticleSummary> items, int page, int size, long totalItems,
		int totalPages) {

}
