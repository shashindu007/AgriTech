package lk.agritech.connect.marketplace.internal.domain;

import java.util.Set;

/**
 * The only steps that can change the status of an order, and who may take them (ATC-070).
 * Completing (ATC-071) and cancelling (ATC-074) come here too.
 */
public enum OrderStep {

	/** Also again, until the buyer has confirmed. */
	SUGGEST_DATE(OrderSide.FARMER, Set.of(OrderStatus.OFFER_ACCEPTED, OrderStatus.AWAITING_CONFIRMATION),
			OrderStatus.AWAITING_CONFIRMATION),

	CONFIRM_DATE(OrderSide.BUYER, Set.of(OrderStatus.AWAITING_CONFIRMATION), OrderStatus.READY_FOR_COLLECTION);

	private final OrderSide side;

	private final Set<OrderStatus> from;

	private final OrderStatus to;

	OrderStep(OrderSide side, Set<OrderStatus> from, OrderStatus to) {
		this.side = side;
		this.from = from;
		this.to = to;
	}

	public boolean isFor(OrderSide side) {
		return this.side == side;
	}

	public boolean isPossibleIn(OrderStatus status) {
		return this.from.contains(status);
	}

	/** The status after this step. */
	public OrderStatus to() {
		return this.to;
	}

}
