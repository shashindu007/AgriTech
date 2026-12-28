package lk.agritech.connect.admin.internal.web.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A listing in a report, for administrators only.
 */
public record ReportedListingResponse(long id, TranslatedNames crop, @Schema(nullable = true) TranslatedNames variety,
		TranslatedNames district, BigDecimal quantityAvailable, TranslatedNames unit,
		@Schema(nullable = true) BigDecimal askingPricePerUnit, String status) {

}
