package lk.agritech.connect.guidance.internal.web.dto;

/** Limits shared by the guidance request records (ATC-042). */
final class GuidanceLimits {

	/** Longest article text. The steps of one guide fit well within it. */
	static final int BODY_MAX = 20_000;

	/** Longest reason for sending back, correcting or archiving. */
	static final int REASON_MAX = 500;

	/**
	 * Empty (no link), or a web link: the same rule as the database check on
	 * {@code source_url}.
	 */
	static final String WEB_LINK = "^\\s*$|^\\s*https?://\\S+\\s*$";

	/** What "safetyWordingChecked" means, the same in every request (ATC-046). */
	static final String SAFETY_CHECK = "True when a fluent Sinhala speaker checked the safety wording. Needed for a "
			+ "Sinhala article that tells farmers to contact an officer.";

	private GuidanceLimits() {
	}

}
