package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.marketplace.internal.domain.DeliveryOption;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.domain.ListingStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** One of the farmer's own listings (ATC-054). The place is only the district. */
@Schema(description = "One of my produce listings.")
public record ListingResponse(long id,
		@Schema(description = "PLANNED produce is expected, not harvested yet.") ListingKind listingKind, int cropId,
		TranslatedNames crop, @Schema(nullable = true) TranslatedNames variety,
		@Schema(nullable = true, description = "Code of the quality grade, for example A.") String gradeCode,
		BigDecimal quantityTotal, @Schema(description = "What is not sold yet.") BigDecimal quantityAvailable,
		short unitId, TranslatedNames unit,
		@Schema(description = "The harvest date, or for planned produce when it should be ready.") LocalDate readyDate,
		TranslatedNames district,
		@Schema(nullable = true,
				description = "What the farmer asks for one unit, in rupees.") BigDecimal askingPricePerUnit,
		@Schema(nullable = true, description = "The smallest quantity for an offer.") BigDecimal minOrderQuantity,
		@Schema(nullable = true) DeliveryOption deliveryOption, ListingStatus status,
		@Schema(description = "Send it back with a change. An older version is refused (409).") int version,
		@Schema(description = "My photos of this listing, the first one shown first.") List<Long> photoIds) {

}
