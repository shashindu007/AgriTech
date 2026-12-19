package lk.agritech.connect.shared.privacy;

import java.util.regex.Pattern;

/**
 * Hides personal data in text that leaves the app: error reports (Sentry) and log lines
 * (docs/rules/README.md, privacy). Same rules as {@code frontend/src/app/sentry.ts}.
 */
public final class PersonalData {

	private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+");

	// +94, 94 or 0, then 9 digits. A bare 9 digits is not matched: it would also hide
	// IDs.
	private static final Pattern PHONE = Pattern.compile("(?:\\+94|\\b94|\\b0)(?:[\\s-]?\\d){9}\\b");

	// 4 or more decimals, such as 6.927079, is an exact location
	private static final Pattern COORDINATE = Pattern.compile("-?\\d{1,3}\\.\\d{4,}");

	private PersonalData() {
	}

	/**
	 * Replaces emails, phone numbers and exact map points. {@code null} stays
	 * {@code null}.
	 */
	public static String scrub(String text) {
		if (text == null) {
			return null;
		}
		String result = EMAIL.matcher(text).replaceAll("[email]");
		result = PHONE.matcher(result).replaceAll("[phone]");
		return COORDINATE.matcher(result).replaceAll("[location]");
	}

	/** Drops the part after "?", because it can hold a phone number or a location. */
	public static String stripQuery(String url) {
		if (url == null) {
			return null;
		}
		int question = url.indexOf('?');
		return (question < 0) ? url : url.substring(0, question);
	}

}
