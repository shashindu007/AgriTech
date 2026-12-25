package lk.agritech.connect.accounts.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.accounts.internal.domain.PhoneNumber;

/**
 * What an agricultural officer tells about the job (ATC-008).
 *
 * @param officerNumber the officer ID
 * @param districtId the district the officer works in
 * @param serviceArea a smaller area inside the district, or null for the whole district
 * @param phone a Sri Lankan phone number, or null
 */
public record OfficerDetails(
		@NotNull(message = "Enter your officer ID.") @Size(max = 50, message = DealerDetails.NUMBER_SIZE) @Pattern(
				regexp = RegisterFarmerRequest.NO_CONTROL_CHARS, message = BuyerDetails.BAD_CHARS) String officerNumber,
		@NotNull(message = RegisterFarmerRequest.DISTRICT_NEEDED) Integer districtId,
		@Schema(nullable = true) @Size(max = 100, message = "Use at most 100 characters.") @Pattern(
				regexp = RegisterFarmerRequest.NO_CONTROL_CHARS, message = BuyerDetails.BAD_CHARS) String serviceArea,
		@Schema(nullable = true) @Pattern(regexp = PhoneNumber.FORMAT, message = BuyerDetails.PHONE) String phone) {

	public OfficerDetails {
		officerNumber = BuyerDetails.emptyToNull(officerNumber);
		serviceArea = BuyerDetails.emptyToNull(serviceArea);
		phone = BuyerDetails.emptyToNull(phone);
	}

}
