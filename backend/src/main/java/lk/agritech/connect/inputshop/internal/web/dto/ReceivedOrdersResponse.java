package lk.agritech.connect.inputshop.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatus;

/**
 * One page of the orders a dealer received (ATC-083).
 *
 * @param page the page number, from 0
 */
public record ReceivedOrdersResponse(List<ReceivedOrderResponse> items, int page, int size, long totalItems,
		int totalPages,
		@Schema(description = "All my orders by status, also a status without orders.") List<InputOrderCount> counts) {

	/** How many orders have this status. */
	public record InputOrderCount(InputOrderStatus status, long count) {

	}

}
