package lk.agritech.connect.shared.limit;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import io.lettuce.core.RedisConnectionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The limits on requests (ATC-100), with small numbers and without Valkey: the server
 * then counts by itself. {@code RateLimiterTests} uses a real Valkey.
 */
class RequestLimitFilterTests {

	private static final Limit WIDE = new Limit(1000, Duration.ofMinutes(1));

	private static final Limit TWO = new Limit(2, Duration.ofMinutes(1));

	private final AtomicInteger passed = new AtomicInteger();

	@AfterEach
	void signOut() {
		SecurityContextHolder.clearContext();
	}

	@ParameterizedTest
	@CsvSource({ "POST,/api/accounts/sign-in", "POST,/api/accounts/register", "POST,/api/accounts/register/dealer",
			"POST,/api/accounts/password-reset/request", "POST,/api/accounts/password-reset/confirm",
			"POST,/api/accounts/auth/refresh", "POST,/api/accounts/auth/sign-out",
			"GET,/api/accounts/register/form-options" })
	void eachPublicRequestHasALimitPerPlace(String method, String path) throws Exception {
		RequestLimitFilter filter = filter(new LimitProperties(WIDE, TWO, TWO, TWO, TWO, TWO));

		assertThat(call(filter, method, path, "203.0.113.7").getStatus()).isEqualTo(200);
		assertThat(call(filter, method, path, "203.0.113.7").getStatus()).isEqualTo(200);
		MockHttpServletResponse stopped = call(filter, method, path, "203.0.113.7");

		assertThat(stopped.getStatus()).isEqualTo(429);
		assertThat(Integer.parseInt(stopped.getHeader(HttpHeaders.RETRY_AFTER))).isBetween(1, 30);
		assertThat(this.passed).hasValue(2);
		// Another place is not affected
		assertThat(call(filter, method, path, "203.0.113.8").getStatus()).isEqualTo(200);
	}

	@Test
	void registeringDoesNotUseUpTheSignIns() throws Exception {
		RequestLimitFilter filter = filter(new LimitProperties(WIDE, TWO, TWO, TWO, TWO, TWO));
		for (int i = 0; i < 3; i++) {
			call(filter, "POST", "/api/accounts/register", "203.0.113.7");
		}

		assertThat(call(filter, "POST", "/api/accounts/sign-in", "203.0.113.7").getStatus()).isEqualTo(200);
	}

	@Test
	void aSignedInUserIsCountedWhereverTheyAre() throws Exception {
		RequestLimitFilter filter = filter(new LimitProperties(TWO, WIDE, WIDE, WIDE, WIDE, WIDE));
		signIn("17");
		assertThat(call(filter, "GET", "/api/farms/plots", "203.0.113.1").getStatus()).isEqualTo(200);
		assertThat(call(filter, "GET", "/api/farms/farms", "203.0.113.2").getStatus()).isEqualTo(200);
		assertThat(call(filter, "GET", "/api/farms/plots", "203.0.113.3").getStatus()).isEqualTo(429);

		// Someone else behind the same address goes on
		signIn("18");
		assertThat(call(filter, "GET", "/api/farms/plots", "203.0.113.3").getStatus()).isEqualTo(200);
	}

	@Test
	void theHealthCheckIsNeverStopped() throws Exception {
		RequestLimitFilter filter = filter(new LimitProperties(TWO, TWO, TWO, TWO, TWO, TWO));
		for (int i = 0; i < 5; i++) {
			assertThat(call(filter, "GET", "/health", "203.0.113.7").getStatus()).isEqualTo(200);
		}
	}

	private static RequestLimitFilter filter(LimitProperties limits) {
		RateLimiter limiter = new RateLimiter(() -> {
			throw new RedisConnectionException("down");
		});
		return new RequestLimitFilter(limiter, limits, (request, response) -> response.setStatus(429));
	}

	private MockHttpServletResponse call(RequestLimitFilter filter, String method, String path, String clientIp)
			throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest(method, path);
		request.addHeader(ClientPlace.CLIENT_IP, clientIp);
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, (req, res) -> this.passed.incrementAndGet());
		return response;
	}

	private static void signIn(String userId) {
		Jwt token = Jwt.withTokenValue("made-up")
			.header("alg", "HS256")
			.subject(userId)
			.issuedAt(Instant.now())
			.build();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
	}

}
