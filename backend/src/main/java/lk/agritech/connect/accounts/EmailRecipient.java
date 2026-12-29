package lk.agritech.connect.accounts;

/**
 * Who gets an email (ATC-087).
 *
 * @param name the name of the person
 * @param email the email address of the account
 * @param language {@code SI}, {@code TA} or {@code EN}
 */
public record EmailRecipient(String name, String email, String language) {

	/** Never prints the address, for example in a log line. */
	@Override
	public String toString() {
		return "EmailRecipient[****]";
	}

}
