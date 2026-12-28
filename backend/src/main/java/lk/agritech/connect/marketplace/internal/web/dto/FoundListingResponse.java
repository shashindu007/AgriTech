package lk.agritech.connect.marketplace.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.marketplace.internal.domain.DeliveryOption;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A listing as buyers see it in the search (ATC-057) and on its own page (ATC-059). The
 * place is only the district, and nothing here says who the farmer is.
 */
@Schema(description = "An active produce listing.")
public record FoundListingResponse(long id,
		@Schema(description = "PLANNED produce is expected, not harvested yet.") ListingKind listingKind,
		TranslatedNames crop, @Schema(nullable = true) TranslatedNames variety,
		@Schema(nullable = true, description = "Code of the quality grade, for example A.") String gradeCode,
		@Schema(description = "What can still be bought.") BigDecimal quantityAvailable,
		@Schema(nullable = true,
				description = "The smallest quantity for an offer, when there is one. Never more than what is left.") BigDecimal minOrderQuantity,
		TranslatedNames unit, @Schema(description = "COUNT: only whole numbers.") String unitKind,
		@Schema(description = "The harvest date, or for planned produce when it should be ready.") LocalDate readyDate,
		TranslatedNames district,
		@Schema(nullable = true,
				description = "What the farmer asks for one unit, in rupees.") BigDecimal askingPricePerUnit,
		@Schema(nullable = true) DeliveryOption deliveryOption,
		@Schema(description = "Links to the photos that work for a few minutes. "
				+ "A list of listings has only the first one.") List<String> photoUrls,
		@Schema(description = "Whether an administrator has verified the farmer (ATC-060).") boolean sellerVerified) {

}
