package lk.agritech.connect.marketplace.internal.web.dto;

import java.util.List;

import lk.agritech.connect.marketplace.internal.domain.OrderStatus;

/**
 * One page of my orders, the newest first (ATC-070).
 *
 * @param page the page number, from 0
 * @param totalItems all my orders in the chosen status
 * @param counts how many orders I have in every status, also when there are none
 */
public record MyOrdersResponse(List<OrderResponse> items, int page, int size, long totalItems, int totalPages,
		List<OrderCount> counts) {

	public record OrderCount(OrderStatus status, long count) {

	}

}
