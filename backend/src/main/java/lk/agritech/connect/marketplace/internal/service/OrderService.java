package lk.agritech.connect.marketplace.internal.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.marketplace.events.OrderStatusChanged;
import lk.agritech.connect.marketplace.internal.domain.CollectionDate;
import lk.agritech.connect.marketplace.internal.domain.OrderStatus;
import lk.agritech.connect.marketplace.internal.domain.OrderStep;
import lk.agritech.connect.marketplace.internal.repository.OrderQueries;
import lk.agritech.connect.marketplace.internal.repository.OrderQueries.OrderRow;
import lk.agritech.connect.marketplace.internal.web.dto.MyOrdersResponse;
import lk.agritech.connect.marketplace.internal.web.dto.MyOrdersResponse.OrderCount;
import lk.agritech.connect.marketplace.internal.web.dto.OrderDetailsResponse;
import lk.agritech.connect.marketplace.internal.web.dto.OrderDetailsResponse.OrderHistoryEntry;
import lk.agritech.connect.marketplace.internal.web.dto.OrderResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The farmer and the buyer follow their order and agree on the collection date (ATC-070).
 */
@Service
public class OrderService {

	private final OrderQueries orders;

	private final ApplicationEventPublisher events;

	OrderService(OrderQueries orders, ApplicationEventPublisher events) {
		this.orders = orders;
		this.events = events;
	}

	/**
	 * One page of the orders in which this user sells or buys, and how many there are in
	 * every status.
	 * @param status empty for all of them
	 */
	@Transactional(readOnly = true)
	public MyOrdersResponse findMine(long userId, OrderStatus status, int page, int size) {
		Map<OrderStatus, Long> counts = this.orders.countMine(userId);
		List<OrderCount> all = Arrays.stream(OrderStatus.values())
			.map((each) -> new OrderCount(each, counts.getOrDefault(each, 0L)))
			.toList();
		long totalItems = all.stream()
			.filter((each) -> status == null || each.status() == status)
			.mapToLong(OrderCount::count)
			.sum();
		List<OrderResponse> items = this.orders.findMine(userId, status, size, (long) page * size)
			.stream()
			.map(OrderService::toResponse)
			.toList();
		return new MyOrdersResponse(items, page, size, totalItems, (int) ((totalItems + size - 1) / size), all);
	}

	/**
	 * An order with its history.
	 * @throws NotFoundException when the user is not the farmer or the buyer of it (404)
	 */
	@Transactional(readOnly = true)
	public OrderDetailsResponse find(long orderId, long userId) {
		OrderRow order = this.orders.find(orderId, userId).orElseThrow(() -> new NotFoundException("Order"));
		return new OrderDetailsResponse(toResponse(order), this.orders.findHistory(orderId)
			.stream()
			.map((step) -> new OrderHistoryEntry(step.status(), step.changedBy(), step.changedAt(), step.note()))
			.toList());
	}

	/**
	 * The farmer suggests a day, and the buyer has to confirm it. When it is the day that
	 * was already suggested, nothing is saved and nobody is told.
	 * @throws NotFoundException when it is not this user's order (404)
	 * @throws InvalidInputException when the day is over or too far away (400)
	 * @throws ApiException when the user is the buyer (403), or the buyer has already
	 * confirmed or the order is closed (409)
	 */
	@Transactional
	public OrderDetailsResponse suggestDate(long orderId, long userId, LocalDate date) {
		OrderRow order = lockFor(OrderStep.SUGGEST_DATE, orderId, userId);
		if (!CollectionDate.fits(date, Instant.now())) {
			throw new InvalidInputException(List.of(new InvalidField("collectionDate",
					"Choose a day from today to " + CollectionDate.MAX_DAYS + " days from now.")));
		}
		if (!date.equals(order.collectionDate())) {
			save(OrderStep.SUGGEST_DATE, order, userId, date);
		}
		return find(orderId, userId);
	}

	/**
	 * The buyer agrees with the day that the farmer suggested.
	 * @param date the day the buyer looked at
	 * @throws NotFoundException when it is not this user's order (404)
	 * @throws ConflictException when the day is already over (409)
	 * @throws ApiException when the user is the farmer (403), or the farmer changed the
	 * day in the meantime or there is nothing to confirm (409)
	 */
	@Transactional
	public OrderDetailsResponse confirmDate(long orderId, long userId, LocalDate date) {
		OrderRow order = lockFor(OrderStep.CONFIRM_DATE, orderId, userId);
		if (!date.equals(order.collectionDate())) {
			throw new ApiException(ErrorCode.ORDER_CHANGED,
					"The farmer changed the collection date in the meantime. Look at it again, then confirm.");
		}
		if (CollectionDate.isOver(date, Instant.now())) {
			throw new ConflictException("This collection date is over. The farmer has to suggest a new one.");
		}
		save(OrderStep.CONFIRM_DATE, order, userId, date);
		return find(orderId, userId);
	}

	/**
	 * The order, when this user can take this step now. It cannot change until the end.
	 */
	private OrderRow lockFor(OrderStep step, long orderId, long userId) {
		OrderRow order = this.orders.lock(orderId, userId).orElseThrow(() -> new NotFoundException("Order"));
		if (!step.isFor(order.side())) {
			throw new ApiException(ErrorCode.FORBIDDEN, "Only the other side of this order can do this.");
		}
		if (!step.isPossibleIn(order.status())) {
			throw new ApiException(ErrorCode.ORDER_CHANGED,
					"This is not possible in the current status of the order. Look at the order again.");
		}
		return order;
	}

	private void save(OrderStep step, OrderRow order, long userId, LocalDate date) {
		this.orders.saveStep(order, step.to(), date, userId);
		this.events.publishEvent(
				new OrderStatusChanged(order.id(), order.farmerId(), order.buyerId(), userId, step.to().name()));
	}

	private static OrderResponse toResponse(OrderRow order) {
		return new OrderResponse(order.id(), order.listingId(), order.side(), order.crop(), order.variety(),
				order.district(), order.quantity(), order.unit(), order.unitPrice(), order.totalAmount(),
				order.collectionTerms(), order.collectionDate(), order.status(), order.createdAt(), order.completedAt(),
				canTake(OrderStep.SUGGEST_DATE, order), canTake(OrderStep.CONFIRM_DATE, order));
	}

	private static boolean canTake(OrderStep step, OrderRow order) {
		return step.isFor(order.side()) && step.isPossibleIn(order.status());
	}

}
