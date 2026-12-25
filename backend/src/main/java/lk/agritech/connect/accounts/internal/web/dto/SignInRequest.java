package lk.agritech.connect.accounts.internal.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/**
 * Email address and password to sign in (ATC-002). The password rules of sign-up are not
 * checked here: a wrong password is just wrong.
 *
 * @param email the email address of the account
 * @param password the password as typed; spaces count
 */
public record SignInRequest(
		@NotBlank(message = RegisterFarmerRequest.EMAIL_NEEDED) @Email(
				message = RegisterFarmerRequest.EMAIL_FORMAT) @Size(max = 254,
						message = RegisterFarmerRequest.EMAIL_TOO_LONG) String email,
		@NotEmpty(message = PASSWORD_NEEDED) @Size(max = 200, message = PASSWORD_TOO_LONG) String password) {

	static final String PASSWORD_NEEDED = "Enter your password.";

	static final String PASSWORD_TOO_LONG = "The password is too long.";

	public SignInRequest {
		email = (email != null) ? email.strip() : null;
	}

	/** Never print the password, for example in a log line or an error report. */
	@Override
	public String toString() {
		return "SignInRequest[email=" + this.email + ", password=****]";
	}

}
