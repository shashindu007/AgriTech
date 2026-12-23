package lk.agritech.connect.crops;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * An active crop cycle, as the marketplace sees it. The quantity is a plan, not a
 * harvest.
 */
@Schema(description = "One of my active crops, which can be listed as planned produce.")
public record GrowingCrop(long cropCycleId, long plotId, String plotName, int cropId, TranslatedNames crop,
		@Schema(nullable = true) Integer varietyId, @Schema(nullable = true) TranslatedNames variety,
		LocalDate expectedHarvestDate, @Schema(nullable = true) BigDecimal plannedQuantity,
		@Schema(nullable = true) Short plannedUnitId) {

}
