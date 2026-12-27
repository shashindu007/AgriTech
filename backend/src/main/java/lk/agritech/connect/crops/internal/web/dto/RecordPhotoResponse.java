package lk.agritech.connect.crops.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A photo of a crop record (ATC-023). Only its farmer gets it.
 */
public record RecordPhotoResponse(long id,
		@Schema(description = "Ask GET /api/shared/files/{id} for a link to show it.") long fileId,
		@Schema(nullable = true) String caption,
		@Schema(nullable = true, description = "The farm work it is of.") Long activityId, @Schema(nullable = true,
				description = "The harvest it is of. Without both, it is of the crop itself.") Long harvestId) {

}
