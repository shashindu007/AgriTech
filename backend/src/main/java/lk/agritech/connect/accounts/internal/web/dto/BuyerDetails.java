package lk.agritech.connect.accounts.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.accounts.internal.domain.PhoneNumber;

/**
 * What a buyer or trader tells about themselves (ATC-007).
 *
 * @param businessName the business, or null for a person who buys for themselves
 * @param districtId the district, from the district list
 * @param phone a Sri Lankan phone number, or null
 */
public record BuyerDetails(
		@Schema(nullable = true) @Size(max = 100, message = BUSINESS_NAME_SIZE) @Pattern(
				regexp = RegisterFarmerRequest.NO_CONTROL_CHARS, message = BAD_CHARS) String businessName,
		@NotNull(message = RegisterFarmerRequest.DISTRICT_NEEDED) Integer districtId,
		@Schema(nullable = true) @Pattern(regexp = PhoneNumber.FORMAT, message = PHONE) String phone) {

	static final String BUSINESS_NAME_SIZE = "Use at most 100 characters for the business name.";

	static final String BAD_CHARS = "This has characters that are not allowed.";

	static final String PHONE = "Enter a phone number like 077 123 4567.";

	public BuyerDetails {
		businessName = emptyToNull(businessName);
		phone = emptyToNull(phone);
	}

	/** An optional field that was left empty. */
	static String emptyToNull(String text) {
		return (text == null || text.isBlank()) ? null : text.strip();
	}

}
