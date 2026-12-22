package lk.agritech.connect.guidance.internal.domain;

/**
 * When a fluent Sinhala speaker must check the wording before farmers see it (ATC-046): a
 * wrong word in a safety instruction can harm people. The server cannot judge a
 * translation, so an administrator confirms that a person did.
 */
public final class SafetyWording {

	private SafetyWording() {
	}

	/**
	 * Whether a version needs the check: it is in Sinhala, and it is about an issue where
	 * farmers are told to contact an officer ({@link OfficerAdvice}).
	 */
	public static boolean isCheckNeeded(GuidanceLanguage language, ArticleContent content) {
		return language == GuidanceLanguage.SI && OfficerAdvice.isNeeded(content.topic(), content.officerAdvised());
	}

}
