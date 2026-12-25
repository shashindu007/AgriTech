package lk.agritech.connect.accounts.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.accounts.internal.service.RegistrationService;
import lk.agritech.connect.accounts.internal.web.dto.RegisterBuyerRequest;
import lk.agritech.connect.accounts.internal.web.dto.RegisterDealerRequest;
import lk.agritech.connect.accounts.internal.web.dto.RegisterOfficerRequest;
import lk.agritech.connect.accounts.internal.web.dto.RegisterFarmerRequest;
import lk.agritech.connect.accounts.internal.web.dto.RegisterFormOptionsResponse;
import lk.agritech.connect.accounts.internal.web.dto.RegisteredUserResponse;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Creating an account. Open without a token: {@code SecurityConfig} lists
 * {@code POST /api/accounts/register}, the ones for other roles below it, and
 * {@code GET /api/accounts/register/form-options} as public.
 */
@RestController
@RequestMapping("/api/accounts")
@Tag(name = "accounts")
class AccountController {

	private final RegistrationService registration;

	AccountController(RegistrationService registration) {
		this.registration = registration;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Register as a farmer",
			description = "Creates a farmer account with email and password (ATC-001). No token is given: sign in "
					+ "afterwards. A field that breaks a rule is a 400 VALIDATION_FAILED with the field in errors; "
					+ "an email address that already has an account is a 409 CONFLICT.")
	RegisteredUserResponse register(@Valid @RequestBody RegisterFarmerRequest request) {
		return this.registration.registerFarmer(request);
	}

	@PostMapping("/register/buyer")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Register as a buyer or trader",
			description = "The same as for a farmer, with the buyer's own details (ATC-007).")
	RegisteredUserResponse registerBuyer(@Valid @RequestBody RegisterBuyerRequest request) {
		return this.registration.registerBuyer(request);
	}

	@PostMapping("/register/dealer")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Register as an agro-dealer",
			description = "The account has no role until an administrator approves it (ATC-008).")
	RegisteredUserResponse registerDealer(@Valid @RequestBody RegisterDealerRequest request) {
		return this.registration.registerDealer(request);
	}

	@PostMapping("/register/officer")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Register as an agricultural officer",
			description = "The account has no role until an administrator approves it (ATC-008).")
	RegisteredUserResponse registerOfficer(@Valid @RequestBody RegisterOfficerRequest request) {
		return this.registration.registerOfficer(request);
	}

	@GetMapping("/register/form-options")
	@Operation(summary = "Districts for the sign-up form",
			description = "Open without a token, because the person has no account yet. No personal data.")
	RegisterFormOptionsResponse registerFormOptions() {
		return this.registration.formOptions();
	}

}
