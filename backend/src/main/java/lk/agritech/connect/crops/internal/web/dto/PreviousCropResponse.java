package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.internal.domain.CropStage;
import lk.agritech.connect.crops.internal.domain.CycleStatus;
import lk.agritech.connect.crops.internal.domain.Season;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A crop cycle in the farmer's history (ATC-025): a {@link CropCycleResponse} and more.
 */
@Schema(description = "A crop that is finished, or whose plot was removed. It cannot be changed.")
public record PreviousCropResponse(long id, long plotId, String plotName, int cropId, TranslatedNames crop,
		@Schema(nullable = true) Integer varietyId,
		@Schema(nullable = true, description = "Names of the variety. Empty without one.") TranslatedNames variety,
		@Schema(nullable = true) Season season, LocalDate plantingDate, LocalDate expectedHarvestDate,
		@Schema(nullable = true,
				description = "How much the farmer planned to harvest. A plan, not an actual harvest.") BigDecimal plannedQuantity,
		@Schema(nullable = true) Short plannedUnitId,
		@Schema(nullable = true,
				description = "Names of the unit of the planned quantity.") TranslatedNames plannedUnit,
		CropStage currentStage,
		@Schema(description = "Never ACTIVE. ABANDONED when the plot was removed before the crop was completed.") CycleStatus status,
		@Schema(nullable = true) String notes,
		@Schema(nullable = true,
				description = "When the crop was completed. Empty when it was stopped.") Instant finishedAt,
		boolean plotRemoved) {

	/**
	 * @param finishedAt when the cycle was completed, or null
	 * @return the cycle with what only the history shows
	 */
	public static PreviousCropResponse of(CropCycleResponse cycle, Instant finishedAt, boolean plotRemoved) {
		return new PreviousCropResponse(cycle.id(), cycle.plotId(), cycle.plotName(), cycle.cropId(), cycle.crop(),
				cycle.varietyId(), cycle.variety(), cycle.season(), cycle.plantingDate(), cycle.expectedHarvestDate(),
				cycle.plannedQuantity(), cycle.plannedUnitId(), cycle.plannedUnit(), cycle.currentStage(),
				cycle.status(), cycle.notes(), finishedAt, plotRemoved);
	}

}
