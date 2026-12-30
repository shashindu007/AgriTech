package lk.agritech.connect.inputshop.internal.service;

import java.util.List;
import java.util.Map;

import lk.agritech.connect.inputshop.internal.domain.InputOrder;
import lk.agritech.connect.inputshop.internal.repository.InputOrderQueries;
import lk.agritech.connect.inputshop.internal.repository.InputOrderQueries.ItemRow;
import lk.agritech.connect.inputshop.internal.repository.InputOrderQueries.OrderRow;
import lk.agritech.connect.inputshop.internal.web.dto.ReceivedOrderResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ReceivedOrderResponse.InputOrderItem;

import org.springframework.stereotype.Component;

/**
 * Orders with their products, the same for the dealer (ATC-083) and the farmer (ATC-082).
 */
@Component
class InputOrderResponses {

	private final InputOrderQueries orders;

	InputOrderResponses(InputOrderQueries orders) {
		this.orders = orders;
	}

	/** The products of all orders are read with one question. */
	List<ReceivedOrderResponse> of(List<OrderRow> rows) {
		Map<Long, List<ItemRow>> items = this.orders.itemsOf(rows.stream().map((row) -> row.order().id()).toList());
		return rows.stream().map((row) -> toResponse(row, items.getOrDefault(row.order().id(), List.of()))).toList();
	}

	private static ReceivedOrderResponse toResponse(OrderRow row, List<ItemRow> items) {
		InputOrder order = row.order();
		return new ReceivedOrderResponse(order.id(), order.kind(), order.status(), row.total(), row.collection(),
				row.message(), row.createdAt(),
				items.stream()
					.map((item) -> new InputOrderItem(item.productId(), item.name(), item.packageSize(),
							item.packageUnit(), item.quantity(), item.unitPrice()))
					.toList());
	}

}
