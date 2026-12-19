package lk.agritech.connect.guidance.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** What the reviewer confirms when publishing (ATC-046). */
@Schema(description = "What the reviewer confirms when publishing. Can be left out when no check is needed.")
public record PublishGuidanceArticleRequest(
		@Schema(nullable = true, description = GuidanceLimits.SAFETY_CHECK) Boolean safetyWordingChecked) {

}
