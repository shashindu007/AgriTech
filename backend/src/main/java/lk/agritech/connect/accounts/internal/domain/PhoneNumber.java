package lk.agritech.connect.accounts.internal.domain;

/**
 * Sri Lankan phone numbers. People write them in many ways (077 123 4567, +94771234567);
 * they are always saved as {@code +94} and 9 digits.
 */
public final class PhoneNumber {

	/** 0, +94 or 0094 and then 9 digits, with spaces or dashes in between. */
	public static final String FORMAT = "(?:\\+94|0094|0)(?:[ -]?\\d){9}";

	private static final int DIGITS = 9;

	private PhoneNumber() {
	}

	/**
	 * @param phone a number that matches {@link #FORMAT}, or null
	 * @return for example {@code +94771234567}, or null
	 */
	public static String normalize(String phone) {
		if (phone == null) {
			return null;
		}
		String digits = phone.replaceAll("\\D", "");
		return "+94" + digits.substring(digits.length() - DIGITS);
	}

}
