package lk.agritech.connect.accounts.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.accounts.internal.domain.PhoneNumber;

/**
 * What a farmer tells about themselves (ATC-004). Only the district is needed.
 *
 * @param districtId the district of the farm, from the district list
 * @param village the village or town, or null
 * @param phone a Sri Lankan phone number, or null; private unless the farmer shares it
 * (ATC-006)
 * @param farmingSince the year the farmer started farming, or null
 * @param about a few words about the farm, or null
 */
public record FarmerDetails(@NotNull(message = RegisterFarmerRequest.DISTRICT_NEEDED) Integer districtId,
		@Schema(nullable = true) @Size(max = 100, message = VILLAGE_SIZE) @Pattern(
				regexp = RegisterFarmerRequest.NO_CONTROL_CHARS, message = BuyerDetails.BAD_CHARS) String village,
		@Schema(nullable = true) @Pattern(regexp = PhoneNumber.FORMAT, message = BuyerDetails.PHONE) String phone,
		@Schema(nullable = true) @Min(value = 1940, message = YEAR) @Max(value = 2100,
				message = YEAR) Integer farmingSince,
		@Schema(nullable = true) @Size(max = 500, message = ABOUT_SIZE) String about) {

	static final String VILLAGE_SIZE = "Use at most 100 characters for the village.";

	public static final String YEAR = "Enter a year from 1940 until this year.";

	static final String ABOUT_SIZE = "Use at most 500 characters.";

	public FarmerDetails {
		village = BuyerDetails.emptyToNull(village);
		phone = BuyerDetails.emptyToNull(phone);
		about = BuyerDetails.emptyToNull(about);
	}

}
