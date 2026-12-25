package lk.agritech.connect.accounts.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.accounts.internal.service.LanguageService;
import lk.agritech.connect.accounts.internal.web.dto.LanguageRequest;
import lk.agritech.connect.accounts.internal.web.dto.UserResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's language (ATC-005). */
@RestController
@RequestMapping("/api/accounts/me/language")
@PreAuthorize("isAuthenticated()")
@Tag(name = "accounts")
class LanguageController {

	private final LanguageService languages;

	LanguageController(LanguageService languages) {
		this.languages = languages;
	}

	@PutMapping
	@Operation(summary = "Choose my language",
			description = "SI, EN or TA. The website opens in it after every sign-in; emails use it too. 400 "
					+ "VALIDATION_FAILED for another value.")
	UserResponse save(@Valid @RequestBody LanguageRequest request, @AuthenticationPrincipal Jwt user) {
		return this.languages.save(Long.parseLong(user.getSubject()), request.language());
	}

}
