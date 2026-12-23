package lk.agritech.connect.crops.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** A quality grade the farmer can give a harvest (ATC-022). */
@Schema(description = "A quality grade.")
public record QualityGradeResponse(int id, @Schema(description = "Short code, for example A.") String code,
		@Schema(nullable = true,
				description = "What the grade means. Empty until the team agrees.") String description) {

}
