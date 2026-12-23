package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** An actual harvest of one of the farmer's crop cycles (ATC-022). */
@Schema(description = "What was really harvested from one of my crop cycles. The expected harvest is the planned "
		+ "quantity of the crop cycle.")
public record HarvestResponse(long id, LocalDate harvestDate,
		@Schema(description = "Everything that was harvested, also the lost part.") BigDecimal quantity, short unitId,
		TranslatedNames unit, @Schema(nullable = true) Integer gradeId,
		@Schema(nullable = true, description = "Code of the quality grade, for example A.") String gradeCode,
		@Schema(nullable = true, description = "The lost part, in the same unit.") BigDecimal lossQuantity,
		@Schema(nullable = true) String lossReason, @Schema(nullable = true) String notes) {

}
