package lk.agritech.connect.marketplace.internal.domain;

/** Where a sale is now (ATC-070). {@link OrderStep} says what can come next. */
public enum OrderStatus {

	OFFER_ACCEPTED, AWAITING_CONFIRMATION, READY_FOR_COLLECTION, COMPLETED, CANCELLED

}
