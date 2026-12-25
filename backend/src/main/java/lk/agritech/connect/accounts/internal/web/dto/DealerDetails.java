package lk.agritech.connect.accounts.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.accounts.internal.domain.PhoneNumber;

/**
 * What an agro-dealer tells about the business (ATC-008).
 *
 * @param registrationNumber the business registration number
 * @param districtId the district of the business
 * @param phone a Sri Lankan phone number, or null
 */
public record DealerDetails(
		@NotNull(message = "Enter the name of your business.") @Size(max = 100,
				message = BuyerDetails.BUSINESS_NAME_SIZE) @Pattern(regexp = RegisterFarmerRequest.NO_CONTROL_CHARS,
						message = BuyerDetails.BAD_CHARS) String businessName,
		@NotNull(message = "Enter the business registration number.") @Size(max = 50, message = NUMBER_SIZE) @Pattern(
				regexp = RegisterFarmerRequest.NO_CONTROL_CHARS,
				message = BuyerDetails.BAD_CHARS) String registrationNumber,
		@NotNull(message = RegisterFarmerRequest.DISTRICT_NEEDED) Integer districtId,
		@Schema(nullable = true) @Pattern(regexp = PhoneNumber.FORMAT, message = BuyerDetails.PHONE) String phone) {

	static final String NUMBER_SIZE = "Use at most 50 characters.";

	public DealerDetails {
		businessName = BuyerDetails.emptyToNull(businessName);
		registrationNumber = BuyerDetails.emptyToNull(registrationNumber);
		phone = BuyerDetails.emptyToNull(phone);
	}

}
