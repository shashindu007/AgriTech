package lk.agritech.connect.admin.internal.domain;

/** What an administrator decided (ER diagram; REMOVE comes with ATC-093). */
public enum ModerationAction {

	/** Nothing is wrong. */
	DISMISS,

	WARN,

	/** Takes the listing off the market. */
	HIDE,

	SUSPEND_USER,

	/** Shows a hidden listing again, or opens a suspended account. */
	RESTORE

}
