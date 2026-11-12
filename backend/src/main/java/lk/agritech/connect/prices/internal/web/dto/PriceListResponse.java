package lk.agritech.connect.prices.internal.web.dto;

import java.util.List;

/**
 * One page of the reference price list. {@code page} starts at 0.
 */
public record PriceListResponse(List<MarketPriceResponse> items, int page, int size, long totalItems, int totalPages) {

}
