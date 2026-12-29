package lk.agritech.connect.finance.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** What one crop cost and earned in the chosen days (ATC-030). */
@Schema(description = "What one crop cost and earned in the chosen days.")
public record CropMoney(
		@Schema(nullable = true, description = "Null for income that belongs to no crop.") Long cropCycleId,
		@Schema(nullable = true) TranslatedNames crop, @Schema(nullable = true) String plotName,
		@Schema(description = "True when the farmer removed the plot since.") boolean plotRemoved,
		@Schema(nullable = true) LocalDate plantingDate, @Schema(description = "In rupees.") BigDecimal costLkr,
		@Schema(description = "In rupees.") BigDecimal incomeLkr, @Schema(nullable = true,
				description = "Income minus costs; null when one of them is missing.") BigDecimal resultLkr) {

}
