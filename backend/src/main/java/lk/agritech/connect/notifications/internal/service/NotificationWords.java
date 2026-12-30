package lk.agritech.connect.notifications.internal.service;

import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

import lk.agritech.connect.notifications.NotificationType;

/**
 * The words of a notification that leaves the app, by email (ATC-087) or push (ATC-088).
 * They are in {@code news_en.properties} and {@code news_si.properties}. Tamil gets the
 * English text until a Tamil translation is checked.
 * <p>
 * An email can reach a stranger, and a push message shows on a locked phone. That is why
 * these are only our own words: no name, and nothing that a user typed.
 */
final class NotificationWords {

	private static final NotificationWords ENGLISH = new NotificationWords(lines(Locale.ENGLISH), "cropEn");

	private static final NotificationWords SINHALA = new NotificationWords(lines(Locale.of("si")), "cropSi");

	private final ResourceBundle lines;

	private final String cropParam;

	private NotificationWords(ResourceBundle lines, String cropParam) {
		this.lines = lines;
		this.cropParam = cropParam;
	}

	/**
	 * @param language the language of the user, for example {@code SI}
	 */
	static NotificationWords in(String language) {
		return "SI".equals(language) ? SINHALA : ENGLISH;
	}

	String line(String key) {
		return this.lines.getString(key);
	}

	/** What happened, in one line. */
	String news(NotificationType type, Map<String, String> params) {
		String exact = type + "." + params.get("result");
		return line(this.lines.containsKey(exact) ? exact : type.name()).replace("{work}", work(params));
	}

	/**
	 * The crop it is about, from our own list of crops.
	 * @return null when it is not about a crop
	 */
	String crop(Map<String, String> params) {
		return params.getOrDefault(this.cropParam, params.get("cropEn"));
	}

	/** The kind of work, never the words of the farmer for it. */
	private String work(Map<String, String> params) {
		String kind = "work." + params.get("work");
		return line(this.lines.containsKey(kind) ? kind : "work.OTHER");
	}

	/** Never another language than the one asked for. */
	static ResourceBundle lines(Locale language) {
		return ResourceBundle.getBundle("lk.agritech.connect.notifications.news", language,
				ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
	}

}
