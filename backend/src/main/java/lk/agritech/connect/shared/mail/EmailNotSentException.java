package lk.agritech.connect.shared.mail;

/**
 * The email server did not take an email. It has only the kind of problem and no cause,
 * because the message of the server often repeats the address.
 */
public class EmailNotSentException extends RuntimeException {

	public EmailNotSentException(String kind) {
		super(kind);
	}

}
