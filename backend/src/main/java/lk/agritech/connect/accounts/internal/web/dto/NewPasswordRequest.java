package lk.agritech.connect.accounts.internal.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A new password with the code from the reset link (ATC-003). The password rules are the
 * same as at sign-up.
 *
 * @param token the code from the link in the email
 * @param newPassword 8 to 72 characters with at least one letter and one number
 */
public record NewPasswordRequest(@NotBlank(message = LINK_NEEDED) @Size(max = 100, message = LINK_NEEDED) String token,
		@NotNull(message = RegisterFarmerRequest.PASSWORD_SIZE) @Size(min = 8, max = 72,
				message = RegisterFarmerRequest.PASSWORD_SIZE) @Pattern(regexp = RegisterFarmerRequest.LETTER_AND_DIGIT,
						message = RegisterFarmerRequest.PASSWORD_MIX) String newPassword) {

	static final String LINK_NEEDED = "Open the link from the email again.";

	/**
	 * Never print the code or the password, for example in a log line or an error report.
	 */
	@Override
	public String toString() {
		return "NewPasswordRequest[token=****, newPassword=****]";
	}

}
