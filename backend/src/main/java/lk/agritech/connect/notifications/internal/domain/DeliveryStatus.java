package lk.agritech.connect.notifications.internal.domain;

/** What happened to something that has to leave the app (ATC-087). */
public enum DeliveryStatus {

	/** Not sent yet; a job tries it at the next time. */
	WAITING,

	/** The email server, or the push service of at least one browser, took it. */
	SENT,

	/** Tried often enough without success. */
	FAILED,

	/**
	 * Not wanted any more, too old, too many emails today, read in the app before the
	 * push message, or there is nowhere to send it.
	 */
	SKIPPED

}
