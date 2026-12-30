package lk.agritech.connect.shared.mail;

/** Sends emails, in the background or while the caller waits. */
public interface EmailSender {

	/**
	 * Hands the email over and returns at once, so a request never waits for the email
	 * server and its answer takes the same time whether an email went out or not. A
	 * failure is written to the log, never thrown: call it after the transaction that the
	 * email is about.
	 */
	void send(Email email);

	/**
	 * Waits until the email server took the email, for a background job that tries again
	 * later (ATC-087). It can take many seconds, so never call it inside a transaction.
	 * @throws EmailNotSentException when the server did not take it, or none is set
	 */
	void sendAndWait(Email email);

}
