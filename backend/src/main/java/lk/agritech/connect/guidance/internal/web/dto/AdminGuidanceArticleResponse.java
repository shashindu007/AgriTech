package lk.agritech.connect.guidance.internal.web.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.domain.ArticleType;
import lk.agritech.connect.guidance.internal.domain.CropStage;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;

/**
 * One version of an article in any status, with its text and review details, for
 * administrators (ATC-042).
 */
@Schema(description = "A guidance article as administrators see it, in any status.")
public record AdminGuidanceArticleResponse(long id,
		@Schema(description = "The same article in other languages shares this group.") UUID translationGroupId,
		ArticleStatus status, ArticleType articleType,
		@Schema(nullable = true, description = "Empty when the article is for every crop.") GuidanceCrop crop,
		@Schema(nullable = true, description = "Empty when the article is for every stage.") CropStage cropStage,
		GuidanceTopic topic, GuidanceLanguage language, String title, String body,
		@Schema(nullable = true, description = "Empty only in a draft that has no source yet.") String sourceName,
		@Schema(nullable = true) String sourceUrl, @Schema(nullable = true) LocalDate sourcePublishedOn,
		@Schema(description = "The districts it is meant for; empty when it is not for one area.") List<Integer> districtIds,
		@Schema(nullable = true, description = "Who wrote it.") Long authorId,
		@Schema(nullable = true, description = "The name of the writer.") String authorName,
		@Schema(nullable = true,
				description = "Why a reviewer sent it back to draft. Empty after it is sent for review again.") String reviewNote,
		@Schema(nullable = true, description = "Who last approved its text.") Long reviewedBy,
		@Schema(nullable = true) Instant reviewedAt,
		@Schema(nullable = true,
				description = "When it was first published. Kept when it is corrected.") Instant publishedAt,
		Instant createdAt, @Schema(description = "When it was last saved.") Instant updatedAt,
		@Schema(description = "The saved choice to tell farmers to contact an officer (ATC-044). Some topics "
				+ "always do, whatever is saved: see the form options.") boolean officerAdvised,
		@Schema(description = "Every language version of this article, this one too (ATC-046).") List<AdminGuidanceVersion> versions,
		@Schema(description = "A fluent Sinhala speaker must check its wording before it is published.") boolean safetyCheckNeeded,
		@Schema(nullable = true,
				description = "Who confirmed that its wording was checked. Empty when nobody did.") Long safetyCheckedBy,
		@Schema(nullable = true) Instant safetyCheckedAt) {

}
