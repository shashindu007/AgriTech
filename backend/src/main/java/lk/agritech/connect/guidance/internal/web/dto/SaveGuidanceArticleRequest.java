package lk.agritech.connect.guidance.internal.web.dto;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.guidance.internal.domain.ArticleContent;
import lk.agritech.connect.guidance.internal.domain.ArticleType;
import lk.agritech.connect.guidance.internal.domain.CropStage;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;

/**
 * A new draft, or a change to a draft or an article in review (ATC-042). The source can
 * be left out while writing, but is needed before the article is sent for review.
 */
@Schema(description = "A guidance article as written by an administrator. Use only approved material: never "
		+ "invent advice, amounts or doses.")
public record SaveGuidanceArticleRequest(@NotNull(message = "Choose guide or advisory.") ArticleType articleType,
		@Schema(nullable = true, description = "Leave empty when the article is for every crop.") @Positive(
				message = "Choose a crop from the list.") Integer cropId,
		@Schema(nullable = true, description = "Leave empty when the article is for every stage.") CropStage cropStage,
		@NotNull(message = "Choose a topic.") GuidanceTopic topic,
		@NotNull(message = "Choose the language this text is written in.") GuidanceLanguage language,
		@NotBlank(message = "Enter a title.") @Size(max = 200,
				message = "Keep the title to 200 characters or fewer.") String title,
		@Schema(description = "The steps, one per line.") @NotBlank(message = "Enter the text of the article.") @Size(
				max = GuidanceLimits.BODY_MAX, message = "Keep the text to 20000 characters or fewer.") String body,
		@Schema(nullable = true,
				description = "For example the Department of Agriculture. Needed before review.") @Size(max = 150,
						message = "Keep the source name to 150 characters or fewer.") String sourceName,
		@Schema(nullable = true) @Size(max = 500, message = "Keep the link to 500 characters or fewer.") @Pattern(
				regexp = GuidanceLimits.WEB_LINK,
				message = "Enter a link that starts with http:// or https://.") String sourceUrl,
		@Schema(nullable = true, description = "When the source published it, if known.") @PastOrPresent(
				message = "The source date cannot be in the future.") LocalDate sourcePublishedOn,
		@Schema(nullable = true,
				description = "The districts it is meant for. Leave empty when it is not for one "
						+ "area (ATC-043).") @Size(
								max = 25,
								message = "Choose 25 districts or fewer.") List<@NotNull(
										message = "Choose districts from the list.") @Positive(
												message = "Choose districts from the list.") Integer> districtIds,
		@Schema(description = "Whether farmers are told to contact an agricultural officer (ATC-044). Pest, "
				+ "disease and safe handling articles always do.") @NotNull(
						message = "Say whether farmers should contact an officer.") Boolean officerAdvised) {

	/** The content to save: text trimmed, empty optional values as null. */
	public ArticleContent content() {
		return new ArticleContent(this.articleType, this.cropId, this.cropStage, this.topic,
				ArticleContent.clean(this.title), ArticleContent.clean(this.body),
				ArticleContent.clean(this.sourceName), ArticleContent.clean(this.sourceUrl), this.sourcePublishedOn,
				this.districtIds, this.officerAdvised);
	}

}
