package lk.agritech.connect.shared.mail;

/**
 * Sends emails in the background, so the request that asks for one never waits for the
 * email server and its answer takes the same time whether an email went out or not.
 */
public interface EmailSender {

	/**
	 * Hands the email over and returns at once. A failure is written to the log, never
	 * thrown: call it after the transaction that the email is about.
	 */
	void send(Email email);

}
