package lk.agritech.connect.shared.limit;

import java.io.IOException;
import java.time.Duration;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limits how often one user, or one place without a user, may call the API (ATC-100).
 * {@code SecurityConfig} puts it behind the access rules, so it counts only requests that
 * may go on. A stopped request is a 429 with the seconds to wait in {@code Retry-After}.
 */
public class RequestLimitFilter extends OncePerRequestFilter {

	private static final String API = "/api/";

	private static final String ACCOUNTS = "/api/accounts/";

	private final RateLimiter limiter;

	private final LimitProperties limits;

	private final Refusal refusal;

	public RequestLimitFilter(RateLimiter limiter, LimitProperties limits, Refusal refusal) {
		this.limiter = limiter;
		this.limits = limits;
		this.refusal = refusal;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !request.getRequestURI().startsWith(API);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		Duration wait = count(request);
		if (wait.isZero()) {
			chain.doFilter(request, response);
			return;
		}
		// Rounded up, so a program that waits exactly this long is let in
		response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(wait.plusMillis(999).toSeconds()));
		this.refusal.write(request, response);
	}

	private Duration count(HttpServletRequest request) {
		Authentication user = SecurityContextHolder.getContext().getAuthentication();
		if (user instanceof JwtAuthenticationToken) {
			return this.limiter.count("user", user.getName(), this.limits.user());
		}
		String place = ClientPlace.of(request);
		String path = request.getRequestURI();
		if (!"POST".equals(request.getMethod())) {
			return this.limiter.count("open", place, this.limits.open());
		}
		if (path.equals(ACCOUNTS + "sign-in")) {
			return this.limiter.count("sign-in", place, this.limits.signIn());
		}
		if (path.equals(ACCOUNTS + "register") || path.startsWith(ACCOUNTS + "register/")) {
			return this.limiter.count("register", place, this.limits.register());
		}
		if (path.startsWith(ACCOUNTS + "password-reset/")) {
			return this.limiter.count("password-reset", place, this.limits.passwordReset());
		}
		if (path.equals(ACCOUNTS + "auth/refresh")) {
			return this.limiter.count("refresh", place, this.limits.refresh());
		}
		return this.limiter.count("open", place, this.limits.open());
	}

	/** Writes the answer to a request that is stopped. */
	@FunctionalInterface
	public interface Refusal {

		void write(HttpServletRequest request, HttpServletResponse response) throws IOException;

	}

}
