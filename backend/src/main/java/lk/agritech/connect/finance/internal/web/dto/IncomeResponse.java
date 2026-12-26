package lk.agritech.connect.finance.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.finance.internal.domain.IncomeSource;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** Money the farmer received (ATC-027). */
@Schema(description = "Money I received.")
public record IncomeResponse(long id, IncomeSource source, LocalDate incomeDate,
		@Schema(description = "The amount in rupees.") BigDecimal amountLkr,
		@Schema(nullable = true, description = "The crop it came from; null when none was chosen.") Long cropCycleId,
		@Schema(nullable = true) TranslatedNames crop, @Schema(nullable = true) String plotName,
		@Schema(nullable = true) String description) {

}
