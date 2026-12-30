package lk.agritech.connect.inputshop.internal.service;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.inputshop.internal.domain.InputOrder;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatus;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatusChange;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatusChanged;
import lk.agritech.connect.inputshop.internal.repository.InputOrderQueries;
import lk.agritech.connect.inputshop.internal.repository.InputOrderQueries.ItemRow;
import lk.agritech.connect.inputshop.internal.repository.InputOrderQueries.OrderRow;
import lk.agritech.connect.inputshop.internal.web.dto.ReceivedOrderDetailsResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ReceivedOrderResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ReceivedOrderResponse.InputOrderItem;
import lk.agritech.connect.inputshop.internal.web.dto.ReceivedOrdersResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ReceivedOrdersResponse.InputOrderCount;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A dealer handles the orders and enquiries of farmers (ATC-083). Which steps are
 * possible is decided by {@link InputOrder}. This service does not know who hears about a
 * change: the listeners of {@link InputOrderStatusChanged} do that.
 */
@Service
public class ReceivedOrderService {

	private final InputOrderQueries orders;

	private final AccountsApi accounts;

	private final ApplicationEventPublisher events;

	ReceivedOrderService(InputOrderQueries orders, AccountsApi accounts, ApplicationEventPublisher events) {
		this.orders = orders;
		this.accounts = accounts;
		this.events = events;
	}

	/**
	 * One page of the dealer's orders, and how many there are in every status.
	 * @param status null for all of them
	 */
	@Transactional(readOnly = true)
	public ReceivedOrdersResponse findReceived(long dealerId, InputOrderStatus status, int page, int size) {
		Map<InputOrderStatus, Long> amounts = this.orders.countReceived(dealerId);
		List<InputOrderCount> counts = Arrays.stream(InputOrderStatus.values())
			.map((each) -> new InputOrderCount(each, amounts.getOrDefault(each, 0L)))
			.toList();
		long totalItems = counts.stream()
			.filter((each) -> status == null || each.status() == status)
			.mapToLong(InputOrderCount::count)
			.sum();
		List<OrderRow> rows = this.orders.findReceived(dealerId, status, size, (long) page * size);
		return new ReceivedOrdersResponse(toResponses(rows), page, size, totalItems,
				(int) ((totalItems + size - 1) / size), counts);
	}

	/**
	 * One order, with the contact details the farmer shares.
	 * @throws NotFoundException when it is not this dealer's order (404)
	 */
	@Transactional(readOnly = true)
	public ReceivedOrderDetailsResponse find(long orderId, long dealerId) {
		OrderRow row = this.orders.find(orderId, dealerId).orElseThrow(ReceivedOrderService::notFound);
		return new ReceivedOrderDetailsResponse(toResponses(List.of(row)).get(0),
				this.accounts.findSharedContact(row.order().farmerId()), row.order().nextStatuses());
	}

	/**
	 * Takes the next step. The farmer is told about it.
	 * @throws InvalidInputException when an order is cancelled without a reason (400)
	 * @throws NotFoundException when it is not this dealer's order (404)
	 * @throws ApiException when the order changed meanwhile, or this step is not possible
	 * now (409)
	 */
	@Transactional
	public ReceivedOrderDetailsResponse changeStatus(long orderId, long dealerId, InputOrderStatusChange change) {
		if (change.lacksReason()) {
			throw new InvalidInputException(
					List.of(new InvalidField("reason", "Write a reason. The farmer reads it.")));
		}
		InputOrder order = this.orders.lock(orderId, dealerId).orElseThrow(ReceivedOrderService::notFound);
		InputOrderStatusChanged changed = order.change(change, Instant.now())
			.orElseThrow(() -> new ApiException(ErrorCode.ORDER_CHANGED,
					"This is not possible in the current status of the order. Look at the order again."));
		this.orders.saveStatus(orderId, changed.status());
		this.events.publishEvent(changed);
		return find(orderId, dealerId);
	}

	/** The products of all orders are read with one question. */
	private List<ReceivedOrderResponse> toResponses(List<OrderRow> rows) {
		Map<Long, List<ItemRow>> items = this.orders.itemsOf(rows.stream().map((row) -> row.order().id()).toList());
		return rows.stream().map((row) -> toResponse(row, items.getOrDefault(row.order().id(), List.of()))).toList();
	}

	private static ReceivedOrderResponse toResponse(OrderRow row, List<ItemRow> items) {
		InputOrder order = row.order();
		return new ReceivedOrderResponse(order.id(), order.kind(), order.status(), row.total(), row.message(),
				row.createdAt(),
				items.stream()
					.map((item) -> new InputOrderItem(item.productId(), item.name(), item.packageSize(),
							item.packageUnit(), item.quantity(), item.unitPrice()))
					.toList());
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Order");
	}

}
