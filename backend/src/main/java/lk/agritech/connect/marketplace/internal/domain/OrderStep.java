package lk.agritech.connect.marketplace.internal.domain;

import java.util.Set;

/**
 * The only steps that can change the status of an order, and who may take them (ATC-070).
 * No step starts from a completed order (ATC-071) or a cancelled one (ATC-074), so they
 * are locked.
 */
public enum OrderStep {

	/** Also again, until the buyer has confirmed. */
	SUGGEST_DATE(Set.of(OrderSide.FARMER), Set.of(OrderStatus.OFFER_ACCEPTED, OrderStatus.AWAITING_CONFIRMATION),
			OrderStatus.AWAITING_CONFIRMATION),

	CONFIRM_DATE(Set.of(OrderSide.BUYER), Set.of(OrderStatus.AWAITING_CONFIRMATION), OrderStatus.READY_FOR_COLLECTION),

	/** Also again, until the other side has confirmed. The status stays the same. */
	SUGGEST_QUANTITY(Set.of(OrderSide.FARMER, OrderSide.BUYER), Set.of(OrderStatus.READY_FOR_COLLECTION),
			OrderStatus.READY_FOR_COLLECTION),

	/** Only the side that did not enter the final quantity. */
	COMPLETE(Set.of(OrderSide.FARMER, OrderSide.BUYER), Set.of(OrderStatus.READY_FOR_COLLECTION),
			OrderStatus.COMPLETED),

	/** Until the order is completed, also when a final quantity waits. */
	CANCEL(Set.of(OrderSide.FARMER, OrderSide.BUYER),
			Set.of(OrderStatus.OFFER_ACCEPTED, OrderStatus.AWAITING_CONFIRMATION, OrderStatus.READY_FOR_COLLECTION),
			OrderStatus.CANCELLED);

	private final Set<OrderSide> sides;

	private final Set<OrderStatus> from;

	private final OrderStatus to;

	OrderStep(Set<OrderSide> sides, Set<OrderStatus> from, OrderStatus to) {
		this.sides = sides;
		this.from = from;
		this.to = to;
	}

	public boolean isFor(OrderSide side) {
		return this.sides.contains(side);
	}

	public boolean isPossibleIn(OrderStatus status) {
		return this.from.contains(status);
	}

	/** The status after this step. */
	public OrderStatus to() {
		return this.to;
	}

}
