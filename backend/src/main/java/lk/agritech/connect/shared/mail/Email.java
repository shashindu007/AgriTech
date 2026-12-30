package lk.agritech.connect.shared.mail;

/**
 * One plain-text email to one person.
 *
 * @param to the address
 * @param subject the subject line
 * @param text the message, without HTML
 * @param unsubscribeUrl where a mail program sends a POST when the reader presses its own
 * "Unsubscribe" button (RFC 8058); null for an email that everybody must get
 */
public record Email(String to, String subject, String text, String unsubscribeUrl) {

	public Email(String to, String subject, String text) {
		this(to, subject, text, null);
	}

	/** Never prints the address or the text: the text can hold a secret link. */
	@Override
	public String toString() {
		return "Email[subject=" + this.subject + "]";
	}

}
