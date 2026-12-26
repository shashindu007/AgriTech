package lk.agritech.connect.accounts;

/**
 * What a user lets the people they trade with see (ATC-006). A field is null when the
 * user does not share it or has not given it.
 *
 * @param name the name of the person
 * @param phone {@code +94} and 9 digits
 * @param email the email address of the account
 * @param village the village of a farmer
 */
public record SharedContact(String name, String phone, String email, String village) {

	/** Nothing is shared. */
	public static final SharedContact NOTHING = new SharedContact(null, null, null, null);

	/** Never prints the contact details, for example in a log line. */
	@Override
	public String toString() {
		return "SharedContact[****]";
	}

}
