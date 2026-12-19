package lk.agritech.connect.guidance.internal.domain;

import java.time.LocalDate;
import java.util.List;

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
 * @param districtIds the districts it is meant for (ATC-043); empty when it is not for
 * one area
 * @param officerAdvised whether farmers are told to contact an officer (ATC-044); some
 * topics always do, see {@link OfficerAdvice}
 */
public record ArticleContent(ArticleType articleType, Integer cropId, CropStage cropStage, GuidanceTopic topic,
		String title, String body, String sourceName, String sourceUrl, LocalDate sourcePublishedOn,
		List<Integer> districtIds, boolean officerAdvised) {

	/** Districts once each and in order, so two contents with the same tags are equal. */
	public ArticleContent {
		districtIds = (districtIds != null) ? districtIds.stream().distinct().sorted().toList() : List.of();
	}

	/** The text trimmed, or {@code null} when nothing is left. */
	public static String clean(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.strip();
		return trimmed.isEmpty() ? null : trimmed;
	}

}
