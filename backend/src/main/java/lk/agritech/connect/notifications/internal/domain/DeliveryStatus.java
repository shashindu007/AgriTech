package lk.agritech.connect.notifications.internal.domain;

/** What happened to something that has to leave the app (ATC-087). */
public enum DeliveryStatus {

	/** Not sent yet; a job tries it at the next time. */
	WAITING,

	/** The email server took it. */
	SENT,

	/** Tried often enough without success. */
	FAILED,

	/**
	 * Not wanted any more, too old, too many today, or the account cannot get email now.
	 */
	SKIPPED

}
