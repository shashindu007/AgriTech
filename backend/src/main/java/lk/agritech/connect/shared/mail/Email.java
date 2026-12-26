package lk.agritech.connect.shared.mail;

/**
 * One plain-text email to one person.
 *
 * @param to the address
 * @param subject the subject line
 * @param text the message, without HTML
 */
public record Email(String to, String subject, String text) {

	/** Never prints the address or the text: the text can hold a secret link. */
	@Override
	public String toString() {
		return "Email[subject=" + this.subject + "]";
	}

}
