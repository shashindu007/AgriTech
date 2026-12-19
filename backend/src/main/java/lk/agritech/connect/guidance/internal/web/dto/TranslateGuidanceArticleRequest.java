package lk.agritech.connect.guidance.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;

/**
 * The text of an article in another language (ATC-046). Its tags and source are copied
 * from the article it translates.
 */
@Schema(description = "A translation of a guidance article. It must not change the meaning of the advice.")
public record TranslateGuidanceArticleRequest(
		@NotNull(message = "Choose the language this text is written in.") GuidanceLanguage language,
		@NotBlank(message = "Enter a title.") @Size(max = 200,
				message = "Keep the title to 200 characters or fewer.") String title,
		@Schema(description = "The steps, one per line.") @NotBlank(message = "Enter the text of the article.") @Size(
				max = GuidanceLimits.BODY_MAX, message = "Keep the text to 20000 characters or fewer.") String body) {

}
