package lk.agritech.connect.accounts.internal.domain;

import java.util.Locale;

/**
 * The one rule for comparing email addresses: spaces around it do not count, and neither
 * does upper or lower case. Every place that saves or looks up an email uses
 * {@link #normalize}, so {@code Nimal@Example.com } and {@code nimal@example.com} are the
 * same account.
 */
public final class EmailAddress {

	private EmailAddress() {
	}

	/**
	 * @param email an email address as typed
	 * @return the address without surrounding spaces, in lower case
	 */
	public static String normalize(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

}
