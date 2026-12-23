package lk.agritech.connect.marketplace.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What the filters of the produce search can offer (ATC-058): only what has an active
 * listing, so choosing one filter never gives an empty list.
 */
@Schema(description = "Crops, districts and quality grades of the active listings.")
public record ListingFilterOptionsResponse(@Schema(description = "By English name.") List<FilterChoice> crops,
		@Schema(description = "By English name.") List<FilterChoice> districts,
		@Schema(description = "Codes of the quality grades, for example A.") List<String> grades) {

	/** A crop or district. The Sinhala and Tamil names may be null. */
	public record FilterChoice(int id, String nameEn, @Schema(nullable = true) String nameSi,
			@Schema(nullable = true) String nameTa) {

	}

}
