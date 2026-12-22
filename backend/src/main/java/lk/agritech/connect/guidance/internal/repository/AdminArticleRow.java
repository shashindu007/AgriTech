package lk.agritech.connect.guidance.internal.repository;

import java.time.Instant;
import java.util.UUID;

import lk.agritech.connect.guidance.internal.domain.ArticleContent;
import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;

/**
 * One version of an article in any status, as administrators see it (ATC-042).
 *
 * @param body {@code null} in lists, which show only the title
 * @param reviewNote why a reviewer sent it back to draft; {@code null} otherwise
 * @param publishedAt when it was first published; kept when it is corrected
 * @param updatedAt when it was last saved, in any status
 * @param safetyCheckedBy who confirmed that a fluent Sinhala speaker checked this wording
 * (ATC-046); {@code null} when nobody did
 */
public record AdminArticleRow(long id, UUID translationGroupId, ArticleStatus status, GuidanceLanguage language,
		ArticleContent content, String cropNameEn, String cropNameSi, String cropNameTa, Long authorId,
		String reviewNote, Long reviewedBy, Instant reviewedAt, Instant publishedAt, Instant createdAt,
		Instant updatedAt, Long safetyCheckedBy, Instant safetyCheckedAt) {

}
