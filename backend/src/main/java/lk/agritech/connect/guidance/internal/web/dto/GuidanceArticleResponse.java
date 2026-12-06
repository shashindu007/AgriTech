package lk.agritech.connect.guidance.internal.web.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.guidance.internal.domain.ArticleType;
import lk.agritech.connect.guidance.internal.domain.CropStage;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;

/**
 * One published guidance article with its step-by-step text (ATC-039).
 *
 * @param body the text; steps are separate lines
 * @param languages every language this article is published in
 */
@Schema(description = "Published guidance with its text. Always shown with its source and date.")
public record GuidanceArticleResponse(long id, ArticleType articleType,
		@Schema(nullable = true, description = "Empty when the article is not for one crop.") GuidanceCrop crop,
		@Schema(nullable = true, description = "Empty when the article is not for one stage.") CropStage cropStage,
		GuidanceTopic topic, GuidanceLanguage language, String title, String body, GuidanceSource source,
		@Schema(description = "When it was published in AgriTech Connect.") Instant publishedAt,
		List<GuidanceLanguage> languages) {

}
