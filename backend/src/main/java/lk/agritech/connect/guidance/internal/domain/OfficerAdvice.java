package lk.agritech.connect.guidance.internal.domain;

import java.util.List;

/**
 * When a farmer is told to contact an agricultural officer (ATC-044): for high-risk or
 * uncertain issues. This is the only place with the rule; the website shows what the
 * server decides.
 */
public final class OfficerAdvice {

	/**
	 * Topics where a mistake can harm people or lose a crop. Their articles always show
	 * the advice, so it can never be forgotten.
	 */
	public static final List<GuidanceTopic> HIGH_RISK_TOPICS = List.of(GuidanceTopic.PEST_DISEASE,
			GuidanceTopic.SAFE_HANDLING);

	private OfficerAdvice() {
	}

	/**
	 * Whether an article tells the farmer to contact an officer.
	 * @param topic what the article is about
	 * @param officerAdvised whether the writer or reviewer asked for the advice
	 */
	public static boolean isNeeded(GuidanceTopic topic, boolean officerAdvised) {
		return officerAdvised || HIGH_RISK_TOPICS.contains(topic);
	}

}
