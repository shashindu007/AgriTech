package lk.agritech.connect.crops;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A recorded harvest, as the marketplace sees it.
 *
 * @param available the harvest without the loss and what is already in listings
 */
@Schema(description = "One of my recorded harvests, with what is left to list.")
public record HarvestStock(long harvestId, long plotId, int cropId, TranslatedNames crop,
		@Schema(nullable = true) Integer varietyId, @Schema(nullable = true) TranslatedNames variety,
		@Schema(nullable = true) Integer gradeId, @Schema(nullable = true) String gradeCode, LocalDate harvestDate,
		@Schema(description = "What is left to list, in the unit of the harvest.") BigDecimal available, short unitId,
		TranslatedNames unit) {

}
