package lk.agritech.connect.guidance.internal.domain;

import java.time.LocalDate;

/**
 * What a writer or reviewer can change in an article (ATC-042): its tags, text and
 * source. Status, review and dates are set only by the review steps.
 * <p>
 * Text values are already trimmed, and an empty source name, link or note is
 * {@code null}.
 *
 * @param cropId {@code null} when the article is not for one crop
 * @param cropStage {@code null} when the article is not for one stage
 * @param sourceName {@code null} only in a draft; needed before it is sent for review
 */
public record ArticleContent(ArticleType articleType, Integer cropId, CropStage cropStage, GuidanceTopic topic,
		String title, String body, String sourceName, String sourceUrl, LocalDate sourcePublishedOn) {

	/** The text trimmed, or {@code null} when nothing is left. */
	public static String clean(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.strip();
		return trimmed.isEmpty() ? null : trimmed;
	}

}
