package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** The fertilizer used in one activity, as the farmer entered it (ATC-019). */
@Schema(description = "The fertilizer used, as the farmer entered it.")
public record FertilizerUseResponse(String productName, BigDecimal quantity, short unitId, TranslatedNames unit,
		@Schema(nullable = true, description = "What it cost in rupees, when entered.") BigDecimal costLkr) {

}
