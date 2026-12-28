package lk.agritech.connect.admin.internal.domain;

/** What an administrator decided (ER diagram). */
public enum ModerationAction {

	/** Nothing is wrong. */
	DISMISS,

	WARN,

	/** Takes the listing off the market. */
	HIDE,

	/** Takes the listing off the market for good (ATC-093). */
	REMOVE,

	SUSPEND_USER,

	/** Shows a hidden listing again, or opens a suspended account. */
	RESTORE

}
