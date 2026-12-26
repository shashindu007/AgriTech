package lk.agritech.connect.accounts.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.accounts.internal.service.PasswordResetService;
import lk.agritech.connect.accounts.internal.web.dto.NewPasswordRequest;
import lk.agritech.connect.accounts.internal.web.dto.PasswordResetRequest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * A forgotten password (ATC-003). Both endpoints are open without an access token
 * ({@code SecurityConfig}): the person cannot sign in.
 */
@RestController
@RequestMapping("/api/accounts/password-reset")
@Tag(name = "accounts")
class PasswordResetController {

	private final PasswordResetService passwordReset;

	PasswordResetController(PasswordResetService passwordReset) {
		this.passwordReset = passwordReset;
	}

	@PostMapping("/request")
	@ResponseStatus(HttpStatus.ACCEPTED)
	@Operation(summary = "Ask for a link to choose a new password",
			description = "Always 202, whether an account has the email or not. An active account gets an email "
					+ "with a link that works once, for 30 minutes; at most 3 links an hour.")
	void request(@Valid @RequestBody PasswordResetRequest request) {
		this.passwordReset.sendLink(request.email());
	}

	@PostMapping("/confirm")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Choose a new password with the code from the link",
			description = "Ends every session of the account, so the user signs in again. 400 BAD_REQUEST when the "
					+ "link is unknown, used or older than 30 minutes; 400 VALIDATION_FAILED when the password "
					+ "breaks the sign-up rules.")
	void confirm(@Valid @RequestBody NewPasswordRequest request) {
		this.passwordReset.choosePassword(request.token(), request.newPassword());
	}

}
