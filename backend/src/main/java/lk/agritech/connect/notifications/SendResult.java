package lk.agritech.connect.notifications;

/** What happened to a notification (ATC-086). Most callers do not need to know. */
public enum SendResult {

	/** It is in the user's list. */
	SENT,

	/** The user got the same event before, so nothing was added. */
	ALREADY_SENT,

	/** The user does not want notifications of this type, so nothing was added. */
	SWITCHED_OFF

}
