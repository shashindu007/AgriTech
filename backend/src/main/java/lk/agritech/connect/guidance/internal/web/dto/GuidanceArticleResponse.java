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
 * @param versions the same languages, each with the ID of its version
 */
@Schema(description = "Published guidance with its text. Always shown with its source and date.")
public record GuidanceArticleResponse(long id, ArticleType articleType,
		@Schema(nullable = true, description = "Empty when the article is not for one crop.") GuidanceCrop crop,
		@Schema(nullable = true, description = "Empty when the article is not for one stage.") CropStage cropStage,
		GuidanceTopic topic,
		@Schema(description = "The districts it is meant for. Empty when it is not for one area: then it is never "
				+ "claimed to be for a district.") List<GuidanceDistrict> districts,
		GuidanceLanguage language, String title, String body, GuidanceSource source,
		@Schema(description = "When it was published in AgriTech Connect.") Instant publishedAt,
		@Schema(nullable = true,
				description = "When it was last corrected in AgriTech Connect. Empty when it has "
						+ "not changed since it was published.") Instant updatedAt,
		List<GuidanceLanguage> languages,
		@Schema(description = "The published versions, this one too, to switch language (ATC-046).") List<GuidanceVersion> versions,
		@Schema(description = "Show a clear recommendation to contact an agricultural officer (ATC-044): the "
				+ "issue is high-risk or uncertain. Guidance is never a diagnosis.") boolean contactOfficer) {

}
