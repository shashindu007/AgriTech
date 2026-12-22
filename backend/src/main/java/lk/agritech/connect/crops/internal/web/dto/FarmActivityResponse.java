package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.internal.domain.ActivityType;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** Farm work done for one of the farmer's crop cycles (ATC-018, ATC-019). */
@Schema(description = "Farm work done for one of my crop cycles.")
public record FarmActivityResponse(long id, ActivityType activityType, LocalDate activityDate,
		@Schema(nullable = true, description = "Only for watering, when known.") BigDecimal waterAmount,
		@Schema(nullable = true) Short waterUnitId,
		@Schema(nullable = true, description = "Names of the unit of the water amount.") TranslatedNames waterUnit,
		@Schema(nullable = true) String notes,
		@Schema(nullable = true, description = "Only for FERTILIZING.") FertilizerUseResponse fertilizer) {

}
