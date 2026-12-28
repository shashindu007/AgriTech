package lk.agritech.connect.admin.internal.web.dto;

import java.util.List;

/**
 * One page (ATC-093).
 *
 * @param page the page number, from 0
 */
public record ModerationListingPageResponse(List<ModerationListingResponse> items, int page, int size, long totalItems,
		int totalPages) {

}
