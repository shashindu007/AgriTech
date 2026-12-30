package lk.agritech.connect.inputshop.internal.web.dto;

import java.util.List;

/**
 * One page of the orders and enquiries a farmer sent (ATC-082).
 *
 * @param page the page number, from 0
 */
public record PlacedOrdersResponse(List<PlacedOrderResponse> items, int page, int size, long totalItems,
		int totalPages) {

}
