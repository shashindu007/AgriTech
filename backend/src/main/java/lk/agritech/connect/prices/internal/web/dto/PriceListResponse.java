package lk.agritech.connect.prices.internal.web.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One page of the reference price list. {@code page} starts at 0. {@code lastUpdatedAt}
 * says when the newest price in the whole filtered list (not only this page) was saved in
 * AgriTech Connect (ATC-050), so nobody takes old data for live prices.
 */
public record PriceListResponse(List<MarketPriceResponse> items, int page, int size, long totalItems, int totalPages,
		@Schema(description = "When a price in this list (all pages, with the same filters) was last saved "
				+ "in AgriTech Connect. Empty when the list is empty.") Instant lastUpdatedAt) {

}
