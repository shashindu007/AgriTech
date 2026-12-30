package lk.agritech.connect.notifications.internal.service;

import lk.agritech.connect.notifications.internal.domain.DeliveryStatus;

/**
 * What came of one try to send a notification.
 *
 * @param status {@link DeliveryStatus#WAITING} when it did not work this time
 * @param problem the kind of problem, or null. Never an address or a text: it is saved
 * and logged
 */
record DeliveryOutcome(DeliveryStatus status, String problem) {

	static final DeliveryOutcome SENT = new DeliveryOutcome(DeliveryStatus.SENT, null);

	/** Nobody wants it any more, or there is nowhere to send it. */
	static final DeliveryOutcome SKIPPED = new DeliveryOutcome(DeliveryStatus.SKIPPED, null);

	static DeliveryOutcome skipped(String problem) {
		return new DeliveryOutcome(DeliveryStatus.SKIPPED, problem);
	}

	/** Worth another try later. */
	static DeliveryOutcome failed(String problem) {
		return new DeliveryOutcome(DeliveryStatus.WAITING, problem);
	}

	boolean hasFailed() {
		return this.status == DeliveryStatus.WAITING;
	}

}
