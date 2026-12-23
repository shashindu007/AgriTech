package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A listing as buyers see it in the search (ATC-057). The place is only the district, and
 * nothing here says who the farmer is.
 */
@Schema(description = "An active produce listing.")
public record FoundListingResponse(long id,
		@Schema(description = "PLANNED produce is expected, not harvested yet.") ListingKind listingKind,
		TranslatedNames crop, @Schema(nullable = true) TranslatedNames variety,
		@Schema(nullable = true, description = "Code of the quality grade, for example A.") String gradeCode,
		@Schema(description = "What can still be bought.") BigDecimal quantityAvailable, TranslatedNames unit,
		@Schema(description = "The harvest date, or for planned produce when it should be ready.") LocalDate readyDate,
		TranslatedNames district) {

}
