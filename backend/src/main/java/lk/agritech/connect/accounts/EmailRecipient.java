package lk.agritech.connect.accounts;

/**
 * Who gets an email (ATC-087). Without the name: nobody checked that the address belongs
 * to this person, so an email never says whose account it is.
 *
 * @param email the email address of the account
 * @param language {@code SI}, {@code TA} or {@code EN}
 */
public record EmailRecipient(String email, String language) {

	/** Never prints the address, for example in a log line. */
	@Override
	public String toString() {
		return "EmailRecipient[****]";
	}

}
