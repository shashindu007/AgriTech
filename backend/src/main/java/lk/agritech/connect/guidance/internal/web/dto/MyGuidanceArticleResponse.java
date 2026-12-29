package lk.agritech.connect.guidance.internal.web.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.domain.ArticleType;
import lk.agritech.connect.guidance.internal.domain.CropStage;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;

/**
 * One article for the officer who wrote it (ATC-041). Unlike
 * {@link AdminGuidanceArticleResponse}, it never says which administrator reviewed it.
 */
@Schema(description = "Advice as the officer who wrote it sees it, in any status.")
public record MyGuidanceArticleResponse(long id, ArticleStatus status, ArticleType articleType,
		@Schema(nullable = true, description = "Empty when the advice is for every crop.") GuidanceCrop crop,
		@Schema(nullable = true, description = "Empty when the advice is for every stage.") CropStage cropStage,
		GuidanceTopic topic, GuidanceLanguage language, String title, String body,
		@Schema(nullable = true, description = "Empty only in a draft that has no source yet.") String sourceName,
		@Schema(nullable = true) String sourceUrl, @Schema(nullable = true) LocalDate sourcePublishedOn,
		@Schema(description = "The districts it is meant for; empty when it is not for one area.") List<Integer> districtIds,
		@Schema(description = "The saved choice to tell farmers to contact an officer (ATC-044).") boolean officerAdvised,
		@Schema(nullable = true,
				description = "What the reviewer wants changed, in a draft that was sent back.") String reviewNote,
		@Schema(nullable = true, description = "When it was first published.") Instant publishedAt,
		@Schema(description = "When it was last saved.") Instant updatedAt) {

	public static MyGuidanceArticleResponse of(AdminGuidanceArticleResponse article) {
		return new MyGuidanceArticleResponse(article.id(), article.status(), article.articleType(), article.crop(),
				article.cropStage(), article.topic(), article.language(), article.title(), article.body(),
				article.sourceName(), article.sourceUrl(), article.sourcePublishedOn(), article.districtIds(),
				article.officerAdvised(), article.reviewNote(), article.publishedAt(), article.updatedAt());
	}

}
