package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.crops.internal.domain.Season;

/**
 * The changed plan of a crop cycle (ATC-016). The plot and the crop stay the same: a
 * cycle is one planting of one crop on one plot, and its costs and harvests belong to it.
 * The service checks what needs two fields or the database, such as the order of the
 * dates.
 *
 * @param varietyId a variety of the crop, or empty
 * @param season the season, or empty
 * @param plantingDate when the crop is planted
 * @param expectedHarvestDate not earlier than the planting date
 * @param plannedQuantity how much the farmer plans to harvest, or empty
 * @param plannedUnitId the weight unit of the planned quantity
 * @param notes free text, or empty
 */
public record UpdateCropCycleRequest(@Schema(nullable = true) Integer varietyId, @Schema(nullable = true) Season season,
		@NotNull(message = PLANTING_DATE_NEEDED) LocalDate plantingDate,
		@NotNull(message = HARVEST_DATE_NEEDED) LocalDate expectedHarvestDate,
		@Schema(nullable = true) BigDecimal plannedQuantity, @Schema(nullable = true) Short plannedUnitId,
		@Schema(nullable = true) @Size(max = NOTES_MAX, message = NOTES_SIZE) @Pattern(regexp = NO_NULL_CHARACTER,
				message = BAD_CHARACTER) String notes) {

	static final String PLANTING_DATE_NEEDED = "Enter the planting date.";

	static final String HARVEST_DATE_NEEDED = "Enter the expected harvest date.";

	static final int NOTES_MAX = 2000;

	static final String NOTES_SIZE = "Keep the notes to 2000 characters or fewer.";

	/** The database cannot store a null character. New lines are fine in notes. */
	static final String NO_NULL_CHARACTER = "[^\\x00]*";

	static final String BAD_CHARACTER = "Remove special control characters from the text.";

	public UpdateCropCycleRequest {
		notes = (notes != null && !notes.isBlank()) ? notes.strip() : null;
	}

}
