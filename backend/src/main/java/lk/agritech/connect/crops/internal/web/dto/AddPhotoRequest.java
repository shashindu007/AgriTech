package lk.agritech.connect.crops.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A photo for a crop record (ATC-023).
 *
 * @param fileId an uploaded CROP_PHOTO of this farmer
 * @param caption what the photo shows, or empty
 * @param activityId the work it is of; empty for another photo
 * @param harvestId the harvest it is of; empty for another photo
 */
public record AddPhotoRequest(@NotNull(message = "Choose a photo.") Long fileId,
		@Schema(nullable = true) @Size(max = 200, message = "Keep the caption to 200 characters or fewer.") @Pattern(
				regexp = UpdateCropCycleRequest.NO_NULL_CHARACTER,
				message = UpdateCropCycleRequest.BAD_CHARACTER) String caption,
		@Schema(nullable = true, description = "Farm work of this crop.") Long activityId, @Schema(nullable = true,
				description = "A harvest of this crop. Leave out both for a photo of the crop itself.") Long harvestId) {

	public AddPhotoRequest {
		caption = (caption != null && !caption.isBlank()) ? caption.strip() : null;
	}

}
