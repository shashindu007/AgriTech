package lk.agritech.connect.notifications;

/**
 * How other modules tell a user something (ATC-085). See {@code docs/notifications.md}.
 */
public interface NotificationsApi {

	/**
	 * Puts a notification in the user's list. Call it inside the transaction of the
	 * change it is about, so there is never a notification about a change that was
	 * undone. Without a transaction it throws an exception.
	 * <p>
	 * Sending the same {@code eventKey} to the same user again does nothing. Nothing is
	 * sent either when the user switched this type off (ATC-086), so do not check that
	 * yourself.
	 * @return what happened, for a caller that shows it to the user
	 */
	SendResult send(NewNotification notification);

	/**
	 * Whether this user wants to be told about this type now (ATC-086). Only to show it:
	 * {@link #send} checks it by itself.
	 */
	boolean isWanted(long userId, NotificationType type);

}
