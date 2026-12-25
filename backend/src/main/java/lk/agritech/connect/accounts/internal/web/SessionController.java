package lk.agritech.connect.accounts.internal.web;

import java.time.Duration;
import java.time.Instant;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lk.agritech.connect.accounts.internal.service.SessionService;
import lk.agritech.connect.accounts.internal.service.SessionService.SignedIn;
import lk.agritech.connect.accounts.internal.service.SignInService;
import lk.agritech.connect.accounts.internal.web.dto.SignInRequest;
import lk.agritech.connect.accounts.internal.web.dto.SignedInResponse;
import lk.agritech.connect.accounts.internal.web.dto.UserResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Signing in and out (ATC-002). Sign-in, refresh and sign-out are open without an access
 * token ({@code SecurityConfig}); refresh and sign-out work with the refresh cookie.
 */
@RestController
@RequestMapping("/api/accounts")
@Tag(name = "accounts")
class SessionController {

	static final String REFRESH_COOKIE = "agritech_refresh";

	/** The browser sends the cookie only to refresh and sign-out. */
	static final String COOKIE_PATH = "/api/accounts/auth";

	/**
	 * Set by the Cloudflare Pages Function. Someone who calls the server directly can
	 * write anything in it, so it is used only for the tighter of the two attempt limits.
	 */
	static final String CLIENT_IP = "X-Client-Ip";

	private final SignInService signIn;

	private final SessionService sessions;

	SessionController(SignInService signIn, SessionService sessions) {
		this.signIn = signIn;
		this.sessions = sessions;
	}

	@PostMapping("/sign-in")
	@Operation(summary = "Sign in with email and password",
			description = "Gives an access token for 15 minutes and sets the HttpOnly refresh cookie. Wrong details "
					+ "are one general 401 UNAUTHORIZED, whatever was wrong; too many attempts are a 429 "
					+ "TOO_MANY_REQUESTS.")
	ResponseEntity<SignedInResponse> signIn(@Valid @RequestBody SignInRequest request, HttpServletRequest http) {
		String clientIp = http.getHeader(CLIENT_IP);
		return answer(this.signIn.signIn(request, StringUtils.hasText(clientIp) ? clientIp : http.getRemoteAddr()));
	}

	@PostMapping("/auth/refresh")
	@Operation(summary = "Get a new access token",
			description = "Uses the refresh cookie and replaces it. 401 UNAUTHORIZED when the session has ended.")
	ResponseEntity<SignedInResponse> refresh(
			@Parameter(hidden = true) @CookieValue(name = REFRESH_COOKIE, required = false) String token,
			HttpServletRequest http) {
		refuseOtherSites(http);
		if (!StringUtils.hasText(token)) {
			throw new ApiException(ErrorCode.UNAUTHORIZED, "Sign in to continue.");
		}
		return answer(this.sessions.refresh(token));
	}

	@PostMapping("/auth/sign-out")
	@Operation(summary = "Sign out on this device",
			description = "Ends the session and removes the refresh cookie. Also fine when already signed out.")
	ResponseEntity<Void> signOut(
			@Parameter(hidden = true) @CookieValue(name = REFRESH_COOKIE, required = false) String token,
			HttpServletRequest http) {
		refuseOtherSites(http);
		if (StringUtils.hasText(token)) {
			this.sessions.end(token);
		}
		return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString()).build();
	}

	@GetMapping("/me")
	@PreAuthorize("isAuthenticated()")
	@Operation(summary = "Who is signed in", description = "The user's own name, email, language and current roles.")
	UserResponse me(@AuthenticationPrincipal Jwt jwt) {
		return this.signIn.currentUser(Long.parseLong(jwt.getSubject()));
	}

	/**
	 * The cookie is {@code SameSite=Strict}, so another website cannot send it. This is a
	 * second check: browsers say themselves where a request comes from, and scripts
	 * cannot change that header.
	 */
	private static void refuseOtherSites(HttpServletRequest http) {
		String site = http.getHeader("Sec-Fetch-Site");
		if (site != null && !"same-origin".equals(site)) {
			throw new ApiException(ErrorCode.FORBIDDEN, "This request must come from the AgriTech Connect website.");
		}
	}

	private static ResponseEntity<SignedInResponse> answer(SignedIn signedIn) {
		Duration keepFor = Duration.between(Instant.now(), signedIn.refreshToken().expiresAt());
		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, cookie(signedIn.refreshToken().value(), keepFor).toString())
			.header(HttpHeaders.CACHE_CONTROL, "no-store")
			.body(signedIn.response());
	}

	private static ResponseCookie cookie(String value, Duration maxAge) {
		return ResponseCookie.from(REFRESH_COOKIE, value)
			.httpOnly(true)
			.secure(true)
			.sameSite("Strict")
			.path(COOKIE_PATH)
			.maxAge(maxAge)
			.build();
	}

}
