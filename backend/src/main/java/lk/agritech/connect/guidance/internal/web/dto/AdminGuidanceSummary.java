package lk.agritech.connect.guidance.internal.web.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.domain.ArticleType;
import lk.agritech.connect.guidance.internal.domain.CropStage;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;

/** One article in the administrators' list (ATC-042), without its text. */
@Schema(description = "A guidance article in the review list, without its text.")
public record AdminGuidanceSummary(long id, ArticleStatus status, ArticleType articleType,
		@Schema(nullable = true, description = "Empty when the article is for every crop.") GuidanceCrop crop,
		@Schema(nullable = true, description = "Empty when the article is for every stage.") CropStage cropStage,
		GuidanceTopic topic, GuidanceLanguage language, String title,
		@Schema(nullable = true, description = "Empty only in a draft that has no source yet.") String sourceName,
		@Schema(nullable = true, description = "Why a reviewer sent it back to draft.") String reviewNote,
		@Schema(nullable = true, description = "When it was first published.") Instant publishedAt,
		@Schema(description = "When it was last saved.") Instant updatedAt) {

}
