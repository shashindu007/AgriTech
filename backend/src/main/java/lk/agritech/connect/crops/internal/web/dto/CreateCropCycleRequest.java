package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.crops.internal.domain.Season;

/**
 * A new crop cycle on one of the farmer's plots (ATC-016): the plot, the crop, and the
 * same plan as {@link UpdateCropCycleRequest}.
 *
 * @param plotId the farmer's own plot
 * @param cropId an active crop from the crop list
 */
public record CreateCropCycleRequest(@NotNull(message = "Choose the plot.") Long plotId,
		@NotNull(message = "Choose the crop.") Integer cropId, @Schema(nullable = true) Integer varietyId,
		@Schema(nullable = true) Season season,
		@NotNull(message = UpdateCropCycleRequest.PLANTING_DATE_NEEDED) LocalDate plantingDate,
		@NotNull(message = UpdateCropCycleRequest.HARVEST_DATE_NEEDED) LocalDate expectedHarvestDate,
		@Schema(nullable = true) BigDecimal plannedQuantity, @Schema(nullable = true) Short plannedUnitId,
		@Schema(nullable = true) @Size(max = UpdateCropCycleRequest.NOTES_MAX,
				message = UpdateCropCycleRequest.NOTES_SIZE) @Pattern(regexp = UpdateCropCycleRequest.NO_NULL_CHARACTER,
						message = UpdateCropCycleRequest.BAD_CHARACTER) String notes) {

	/** The plan without the plot and crop, so both requests are checked the same way. */
	public UpdateCropCycleRequest plan() {
		return new UpdateCropCycleRequest(this.varietyId, this.season, this.plantingDate, this.expectedHarvestDate,
				this.plannedQuantity, this.plannedUnitId, this.notes);
	}

}
