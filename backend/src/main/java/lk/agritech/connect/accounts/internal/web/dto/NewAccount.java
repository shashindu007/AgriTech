package lk.agritech.connect.accounts.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The part of every sign-up that makes the account, with the same rules as for a farmer
 * ({@link RegisterFarmerRequest}).
 *
 * @param fullName the name of the person, 2 to 100 characters
 * @param email the email address used to sign in
 * @param password 8 to 72 characters with at least one letter and one number
 * @param preferredLanguage {@code SI}, {@code EN} or {@code TA}; Sinhala when empty
 */
public record NewAccount(
		@NotNull(message = RegisterFarmerRequest.NAME_SIZE) @Size(min = 2, max = 100,
				message = RegisterFarmerRequest.NAME_SIZE) @Pattern(regexp = RegisterFarmerRequest.NO_CONTROL_CHARS,
						message = RegisterFarmerRequest.NAME_INVALID) String fullName,
		@NotBlank(message = RegisterFarmerRequest.EMAIL_NEEDED) @Email(
				message = RegisterFarmerRequest.EMAIL_FORMAT) @Size(max = 254,
						message = RegisterFarmerRequest.EMAIL_TOO_LONG) String email,
		@NotNull(message = RegisterFarmerRequest.PASSWORD_SIZE) @Size(min = 8, max = 72,
				message = RegisterFarmerRequest.PASSWORD_SIZE) @Pattern(regexp = RegisterFarmerRequest.LETTER_AND_DIGIT,
						message = RegisterFarmerRequest.PASSWORD_MIX) String password,
		@Schema(nullable = true, allowableValues = {
				"SI", "TA", "EN" }) @Pattern(regexp = "(?i)SI|TA|EN",
						message = RegisterFarmerRequest.LANGUAGE) String preferredLanguage){

	public NewAccount {
		fullName = (fullName != null) ? fullName.strip() : null;
		email = (email != null) ? email.strip() : null;
	}

	/** Never print the password, for example in a log line or an error report. */
	@Override
	public String toString() {
		return "NewAccount[fullName=" + this.fullName + ", email=" + this.email + ", password=****, preferredLanguage="
				+ this.preferredLanguage + "]";
	}

}
