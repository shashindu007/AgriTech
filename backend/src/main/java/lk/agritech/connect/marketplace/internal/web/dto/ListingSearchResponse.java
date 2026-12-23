package lk.agritech.connect.marketplace.internal.web.dto;

import java.util.List;

/**
 * One page of the produce search (ATC-057): exact matches first, then the newest.
 *
 * @param page the page number, from 0
 */
public record ListingSearchResponse(List<FoundListingResponse> items, int page, int size, long totalItems,
		int totalPages) {

}
