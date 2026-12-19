package lk.agritech.connect.guidance.internal.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.guidance.internal.domain.ArticleType;
import lk.agritech.connect.guidance.internal.domain.CropStage;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;

/**
 * One published guidance article as read from the database.
 *
 * @param cropId {@code null} when the article is not for one crop
 * @param cropStage {@code null} when the article is not for one stage
 * @param body {@code null} in lists, which show only the title
 * @param updatedAt when a published article was last corrected; {@code null} when it has
 * not changed since it was published
 * @param languages the languages the article is published in; empty in lists
 * @param officerAdvised whether the writer asked for contact-officer advice (ATC-044)
 */
public record GuidanceArticleRow(long id, ArticleType articleType, Integer cropId, String cropNameEn, String cropNameSi,
		String cropNameTa, CropStage cropStage, GuidanceTopic topic, GuidanceLanguage language, String title,
		String body, String sourceName, String sourceUrl, LocalDate sourcePublishedOn, Instant publishedAt,
		Instant updatedAt, List<GuidanceLanguage> languages, boolean officerAdvised) {

}
