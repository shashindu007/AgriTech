package lk.agritech.connect.guidance.internal.web.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.guidance.internal.domain.ArticleType;
import lk.agritech.connect.guidance.internal.domain.CropStage;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;

/**
 * A published guidance article in a list: what it is about and where it comes from,
 * without its text. Always shown with its source and date (ATC-040).
 *
 * @param language the language of this version: the reader's, or English when it is not
 * translated yet
 */
@Schema(description = "Published guidance in a list. Always shown with its source and date.")
public record GuidanceArticleSummary(long id, ArticleType articleType,
		@Schema(nullable = true, description = "Empty when the article is not for one crop.") GuidanceCrop crop,
		@Schema(nullable = true, description = "Empty when the article is not for one stage.") CropStage cropStage,
		GuidanceTopic topic,
		@Schema(description = "The districts it is meant for. Empty when it is not for one area: then it is never "
				+ "claimed to be for a district.") List<GuidanceDistrict> districts,
		GuidanceLanguage language,
		@Schema(description = "Every language it is published in (ATC-046).") List<GuidanceLanguage> languages,
		String title, GuidanceSource source,
		@Schema(description = "When it was published in AgriTech Connect.") Instant publishedAt,
		@Schema(nullable = true,
				description = "When it was last corrected in AgriTech Connect. Empty when it has "
						+ "not changed since it was published.") Instant updatedAt,
		@Schema(description = "Show a clear recommendation to contact an agricultural officer (ATC-044): the "
				+ "issue is high-risk or uncertain. Guidance is never a diagnosis.") boolean contactOfficer) {

}
