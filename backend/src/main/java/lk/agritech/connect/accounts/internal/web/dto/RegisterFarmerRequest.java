package lk.agritech.connect.accounts.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * What a farmer fills in to create an account (ATC-001). Release 1 signs up by email; a
 * phone number comes later.
 * <p>
 * Spaces around the name and the email are removed before the checks run, because phone
 * keyboards often add one.
 *
 * @param fullName the farmer's name, 2 to 100 characters
 * @param email the email address used to sign in
 * @param password 8 to 72 characters with at least one letter and one number
 * @param districtId the district of the farm, from the district list
 * @param preferredLanguage {@code si}, {@code en} or {@code ta}; Sinhala when empty
 */
public record RegisterFarmerRequest(
		@NotNull(message = NAME_SIZE) @Size(min = 2, max = 100, message = NAME_SIZE) String fullName,
		@NotBlank(message = EMAIL_NEEDED) @Email(message = EMAIL_FORMAT) @Size(max = 254,
				message = EMAIL_TOO_LONG) String email,
		@NotNull(message = PASSWORD_SIZE) @Size(min = 8, max = 72,
				message = PASSWORD_SIZE) @Pattern(regexp = LETTER_AND_DIGIT, message = PASSWORD_MIX) String password,
		@NotNull(message = DISTRICT_NEEDED) Integer districtId, @Schema(nullable = true, allowableValues = {
				"si", "en", "ta" }) @Pattern(regexp = "si|en|ta", message = LANGUAGE) String preferredLanguage){

	static final String NAME_SIZE = "Enter your name with 2 to 100 letters.";

	static final String EMAIL_NEEDED = "Enter your email address.";

	static final String EMAIL_FORMAT = "Enter an email address like name@example.com.";

	static final String EMAIL_TOO_LONG = "The email address is too long.";

	static final String PASSWORD_SIZE = "Use 8 to 72 characters for the password.";

	static final String PASSWORD_MIX = "Use at least one letter and one number in the password.";

	static final String LETTER_AND_DIGIT = "^(?=.*\\p{L})(?=.*\\d).*$";

	static final String DISTRICT_NEEDED = "Choose your district.";

	static final String LANGUAGE = "Choose Sinhala, English or Tamil.";

	public RegisterFarmerRequest {
		fullName = (fullName != null) ? fullName.strip() : null;
		email = (email != null) ? email.strip() : null;
	}

	/** Never print the password, for example in a log line or an error report. */
	@Override
	public String toString() {
		return "RegisterFarmerRequest[fullName=" + this.fullName + ", email=" + this.email
				+ ", password=****, districtId=" + this.districtId + ", preferredLanguage=" + this.preferredLanguage
				+ "]";
	}

}
