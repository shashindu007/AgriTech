package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.crops.internal.domain.ActivityType;

/**
 * Farm work done for a crop cycle (ATC-018).
 *
 * @param activityType the kind of work
 * @param activityDate the day it was done, not in the future
 * @param waterAmount how much water was used, only for watering, or empty
 * @param waterUnitId the volume unit of the water amount
 * @param notes free text, for example the watering method, or empty
 */
public record RecordActivityRequest(@NotNull(message = "Choose the work done.") ActivityType activityType,
		@NotNull(message = "Enter the date.") LocalDate activityDate, @Schema(nullable = true) BigDecimal waterAmount,
		@Schema(nullable = true) Short waterUnitId,
		@Schema(nullable = true) @Size(max = UpdateCropCycleRequest.NOTES_MAX,
				message = UpdateCropCycleRequest.NOTES_SIZE) @Pattern(regexp = UpdateCropCycleRequest.NO_NULL_CHARACTER,
						message = UpdateCropCycleRequest.BAD_CHARACTER) String notes) {

	public RecordActivityRequest {
		notes = (notes != null && !notes.isBlank()) ? notes.strip() : null;
	}

}
