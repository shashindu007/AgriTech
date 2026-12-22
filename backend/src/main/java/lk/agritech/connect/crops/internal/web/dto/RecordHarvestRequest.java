package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * What was really harvested from a crop cycle on a day (ATC-022).
 *
 * @param harvestDate from the planting date until today
 * @param quantity everything that was harvested, also the lost part
 * @param unitId a weight unit, or pieces
 * @param gradeId a quality grade for this crop, or empty
 * @param lossQuantity the lost part in the same unit, or empty
 * @param lossReason why it was lost, or empty
 * @param notes free text, or empty
 */
public record RecordHarvestRequest(@NotNull(message = "Enter the harvest date.") LocalDate harvestDate,
		@NotNull(message = "Enter the quantity harvested.") BigDecimal quantity,
		@NotNull(message = "Choose the unit.") Short unitId, @Schema(nullable = true) Integer gradeId,
		@Schema(nullable = true) BigDecimal lossQuantity,
		@Schema(nullable = true) @Size(max = 200, message = "Keep the reason to 200 characters or fewer.") @Pattern(
				regexp = "^[^\\p{Cntrl}]*$", message = UpdateCropCycleRequest.BAD_CHARACTER) String lossReason,
		@Schema(nullable = true) @Size(max = UpdateCropCycleRequest.NOTES_MAX,
				message = UpdateCropCycleRequest.NOTES_SIZE) @Pattern(regexp = UpdateCropCycleRequest.NO_NULL_CHARACTER,
						message = UpdateCropCycleRequest.BAD_CHARACTER) String notes) {

	public RecordHarvestRequest {
		lossReason = (lossReason != null && !lossReason.isBlank()) ? lossReason.strip() : null;
		notes = (notes != null && !notes.isBlank()) ? notes.strip() : null;
	}

}
