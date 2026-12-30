package lk.agritech.connect.inputshop.internal.domain;

/**
 * The step a dealer wants to take (ATC-083).
 *
 * @param seen the status the dealer saw, so nobody decides about an order that changed
 * meanwhile
 * @param next the new status
 * @param reason why it is cancelled; null for every other step, because nobody would see
 * it
 */
public record InputOrderStatusChange(InputOrderStatus seen, InputOrderStatus next, String reason) {

	public InputOrderStatusChange {
		boolean written = reason != null && !reason.isBlank();
		reason = (next == InputOrderStatus.CANCELLED && written) ? reason.strip() : null;
	}

	/** The farmer has to know why an order is cancelled. */
	public boolean lacksReason() {
		return this.next == InputOrderStatus.CANCELLED && this.reason == null;
	}

}
