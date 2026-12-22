package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.internal.domain.CropStage;
import lk.agritech.connect.crops.internal.domain.CycleStatus;
import lk.agritech.connect.crops.internal.domain.Season;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** One of the farmer's crop cycles (ATC-016), with the names the screen shows. */
@Schema(description = "One planting of one crop on one of my plots.")
public record CropCycleResponse(long id, long plotId, String plotName, int cropId, TranslatedNames crop,
		@Schema(nullable = true) Integer varietyId,
		@Schema(nullable = true, description = "Names of the variety. Empty without one.") TranslatedNames variety,
		@Schema(nullable = true) Season season, LocalDate plantingDate, LocalDate expectedHarvestDate,
		@Schema(nullable = true,
				description = "How much the farmer plans to harvest. A plan, not an actual harvest.") BigDecimal plannedQuantity,
		@Schema(nullable = true) Short plannedUnitId,
		@Schema(nullable = true,
				description = "Names of the unit of the planned quantity.") TranslatedNames plannedUnit,
		CropStage currentStage, CycleStatus status, @Schema(nullable = true) String notes) {

}
