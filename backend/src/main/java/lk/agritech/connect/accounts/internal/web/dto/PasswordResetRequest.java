package lk.agritech.connect.accounts.internal.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Asks for a link to choose a new password (ATC-003).
 *
 * @param email the email address of the account
 */
public record PasswordResetRequest(@NotBlank(message = RegisterFarmerRequest.EMAIL_NEEDED) @Email(
		message = RegisterFarmerRequest.EMAIL_FORMAT) @Size(max = 254,
				message = RegisterFarmerRequest.EMAIL_TOO_LONG) String email) {

	public PasswordResetRequest {
		email = (email != null) ? email.strip() : null;
	}

	/** Never print the address, for example in a log line or an error report. */
	@Override
	public String toString() {
		return "PasswordResetRequest[email=****]";
	}

}
