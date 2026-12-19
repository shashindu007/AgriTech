package lk.agritech.connect.farms.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A new farm, or the changed details of one (ATC-010). Spaces around the texts are
 * removed before the checks; an empty village is saved as "not given".
 *
 * @param name the farm name, unique among the farmer's farms
 * @param districtId the district from the district list
 * @param village the village or area, or empty
 */
public record SaveFarmRequest(@NotNull(message = NAME_SIZE) @Size(min = 1, max = 100, message = NAME_SIZE) String name,
		@NotNull(message = "Choose the district of the farm.") Short districtId,
		@Schema(nullable = true) @Size(max = 100,
				message = "The village can have at most 100 characters.") String village) {

	static final String NAME_SIZE = "Enter a farm name with up to 100 characters.";

	public SaveFarmRequest {
		name = (name != null) ? name.strip() : null;
		village = (village != null && !village.isBlank()) ? village.strip() : null;
	}

}
