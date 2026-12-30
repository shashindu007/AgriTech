package lk.agritech.connect.accounts;

import java.time.Duration;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.limit.LimitCounts;
import lk.agritech.connect.shared.limit.RateLimiter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Signing in and out (ATC-002) from the outside: the whole security filter chain, a real
 * database and a real Valkey. Made-up people only (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
class SignInApiTests {

	private static final String EMAIL = "test.farmer@example.com";

	private static final String PASSWORD = "paddy2026field";

	private static final String COOKIE = "agritech_refresh";

	private static final String WRONG_DETAILS = "The email address or password is wrong.";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private StringRedisTemplate redis;

	@Autowired
	private RateLimiter limiter;

	@BeforeEach
	void createTheFarmer() {
		cleanUp();
		assertThat(this.mvc.post().uri("/api/accounts/register").contentType(MediaType.APPLICATION_JSON).content("""
				{"fullName": "Test Farmer", "email": "%s", "password": "%s", "districtId": 4}
				""".formatted(EMAIL, PASSWORD)).exchange()).hasStatus(HttpStatus.CREATED);
	}

	@AfterEach
	void cleanUp() {
		this.jdbc.update("delete from sessions");
		this.jdbc.update("delete from farmer_profiles");
		this.jdbc.update("delete from user_roles");
		this.jdbc.update("delete from users");
		LimitCounts.clear(this.limiter, this.redis, "sign-in");
	}

	@Test
	void rightDetailsSignIn() {
		MvcTestResult result = signIn(" Test.Farmer@Example.COM ", PASSWORD);

		assertThat(result).hasStatusOk().hasHeader(HttpHeaders.CACHE_CONTROL, "no-store");
		assertThat(result).bodyJson().extractingPath("$.user.fullName").isEqualTo("Test Farmer");
		assertThat(result).bodyJson().extractingPath("$.user.roles[0]").isEqualTo("FARMER");
		assertThat(getPlots(accessToken(result))).hasStatusOk();
		assertThat(this.jdbc.queryForObject("select last_login_at is not null from users", Boolean.class)).isTrue();
	}

	@Test
	void theRefreshTokenIsOnlyInASafeCookieAndSavedAsAHash() throws Exception {
		MvcTestResult result = signIn(EMAIL, PASSWORD);

		Cookie cookie = cookie(result);
		assertThat(cookie.isHttpOnly()).isTrue();
		assertThat(cookie.getSecure()).isTrue();
		assertThat(cookie.getPath()).isEqualTo("/api/accounts/auth");
		assertThat(cookie.getAttribute("SameSite")).isEqualTo("Strict");
		assertThat(cookie.getMaxAge()).isBetween((int) Duration.ofDays(13).toSeconds(),
				(int) Duration.ofDays(14).toSeconds());
		assertThat(result.getResponse().getContentAsString()).doesNotContain(cookie.getValue());
		assertThat(this.jdbc.queryForObject("select token_hash from sessions", String.class)).hasSize(64)
			.isNotEqualTo(cookie.getValue());
	}

	@Test
	void everyKindOfWrongDetailsGetsTheSameAnswer() {
		assertWrongDetails(signIn(EMAIL, "wrong-password1"));
		assertWrongDetails(signIn("nobody@example.com", PASSWORD));
		assertThat(this.jdbc.queryForObject("select count(*) from sessions", Integer.class)).isZero();
	}

	/** Someone who guesses must not learn that the account exists. */
	@Test
	void onlyTheRightPasswordTellsThatTheAccountIsSuspended() {
		this.jdbc.update("update users set status = 'SUSPENDED'");

		assertWrongDetails(signIn(EMAIL, "wrong-password1"));
		MvcTestResult result = signIn(EMAIL, PASSWORD);

		assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("ACCOUNT_SUSPENDED");
		assertThat(this.jdbc.queryForObject("select count(*) from sessions", Integer.class)).isZero();
	}

	@Test
	void emptyDetailsAreA400WithEachField() {
		MvcTestResult result = signIn("", "");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().contains("email", "password");
	}

	@Test
	void repeatedWrongPasswordsAreLimited() {
		for (int i = 0; i < 5; i++) {
			assertWrongDetails(signIn(EMAIL, "wrong-password1"));
		}

		// Also with the right password, or the limit would tell when it was guessed
		MvcTestResult result = signIn(EMAIL, PASSWORD);

		assertThat(result).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("TOO_MANY_REQUESTS");
		// Another account is not affected, and nor is the owner at another place
		assertWrongDetails(signIn("nobody@example.com", PASSWORD));
		assertThat(signInFrom("203.0.113.7", EMAIL, PASSWORD)).hasStatusOk();
		// The counts are in Valkey, without the email address
		assertThat(this.redis.keys("limits:v1:sign-in*")).isNotEmpty().noneMatch((key) -> key.contains("@"));
	}

	@Test
	void attemptsFromManyPlacesAreLimitedToo() {
		for (int i = 0; i < 30; i++) {
			assertWrongDetails(signInFrom("203.0.113." + i, EMAIL, "wrong-password1"));
		}

		assertThat(signInFrom("203.0.113.99", EMAIL, PASSWORD)).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
	}

	@Test
	void theRightPasswordClearsEarlierMistakes() {
		for (int round = 0; round < 2; round++) {
			for (int i = 0; i < 4; i++) {
				assertWrongDetails(signIn(EMAIL, "wrong-password1"));
			}
			assertThat(signIn(EMAIL, PASSWORD)).hasStatusOk();
		}
	}

	@Test
	void refreshGivesANewAccessTokenAndANewCookie() {
		Cookie first = cookie(signIn(EMAIL, PASSWORD));

		MvcTestResult result = refresh(first);

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.user.email").isEqualTo(EMAIL);
		assertThat(getPlots(accessToken(result))).hasStatusOk();
		assertThat(cookie(result).getValue()).isNotEqualTo(first.getValue());
		assertThat(refresh(cookie(result))).hasStatusOk();
	}

	@Test
	void twoTabsRefreshingTogetherBothStaySignedIn() {
		Cookie shared = cookie(signIn(EMAIL, PASSWORD));

		MvcTestResult one = refresh(shared);
		MvcTestResult two = refresh(shared);

		assertThat(refresh(cookie(one))).hasStatusOk();
		assertThat(refresh(cookie(two))).hasStatusOk();
	}

	@Test
	void aUsedTokenThatComesBackEndsEverySession() {
		Cookie otherDevice = cookie(signIn(EMAIL, PASSWORD));
		Cookie stolen = cookie(signIn(EMAIL, PASSWORD));
		Cookie current = cookie(refresh(stolen));
		this.jdbc.update("update sessions set replaced_at = replaced_at - interval '11 seconds'");

		assertSessionOver(refresh(stolen));

		assertSessionOver(refresh(current));
		assertSessionOver(refresh(otherDevice));
	}

	@Test
	void signingOutEndsThisSessionOnly() {
		Cookie otherDevice = cookie(signIn(EMAIL, PASSWORD));
		Cookie thisDevice = cookie(signIn(EMAIL, PASSWORD));

		MvcTestResult result = this.mvc.post().uri("/api/accounts/auth/sign-out").cookie(thisDevice).exchange();

		assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(cookie(result).getMaxAge()).isZero();
		assertSessionOver(refresh(thisDevice));
		assertThat(refresh(otherDevice)).hasStatusOk();
	}

	@Test
	void aSessionWithoutUseExpires() {
		Cookie cookie = cookie(signIn(EMAIL, PASSWORD));
		this.jdbc.update("update sessions set expires_at = now() - interval '1 second'");

		assertSessionOver(refresh(cookie));

		// The next sign-in clears away what expired
		signIn(EMAIL, PASSWORD);
		assertThat(this.jdbc.queryForObject("select count(*) from sessions", Integer.class)).isOne();
	}

	@Test
	void aSessionNeverLastsLongerThanItsMaximum() {
		Cookie cookie = cookie(signIn(EMAIL, PASSWORD));
		this.jdbc.update("""
				update sessions set expires_at = now() + interval '1 hour',
				                    family_expires_at = now() + interval '1 hour'
				""");

		assertThat(cookie(refresh(cookie)).getMaxAge()).isBetween(3500, 3600);
	}

	@Test
	void aSuspendedUserCannotRefresh() {
		Cookie cookie = cookie(signIn(EMAIL, PASSWORD));
		this.jdbc.update("update users set status = 'SUSPENDED'");

		assertSessionOver(refresh(cookie));

		// Ended for good, also when the account is opened again
		this.jdbc.update("update users set status = 'ACTIVE'");
		assertSessionOver(refresh(cookie));
	}

	@Test
	void refreshWithoutAKnownCookieIs401() {
		assertThat(this.mvc.post().uri("/api/accounts/auth/refresh").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		assertSessionOver(refresh(new Cookie(COOKIE, "made-up")));
	}

	@Test
	void anotherWebsiteCannotUseTheCookie() {
		Cookie cookie = cookie(signIn(EMAIL, PASSWORD));

		for (String path : new String[] { "/api/accounts/auth/refresh", "/api/accounts/auth/sign-out" }) {
			assertThat(this.mvc.post().uri(path).cookie(cookie).header("Sec-Fetch-Site", "cross-site").exchange())
				.hasStatus(HttpStatus.FORBIDDEN);
		}
		assertThat(this.mvc.post()
			.uri("/api/accounts/auth/refresh")
			.cookie(cookie)
			.header("Sec-Fetch-Site", "same-origin")
			.exchange()).hasStatusOk();
	}

	@Test
	void meShowsTheRolesAsTheyAreNow() {
		String token = accessToken(signIn(EMAIL, PASSWORD));
		this.jdbc.update("insert into user_roles (user_id, role_id) select id, 2 from users");

		MvcTestResult result = me(token);

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.roles").asArray().containsExactly("FARMER", "BUYER");
		this.jdbc.update("update users set status = 'SUSPENDED'");
		assertThat(me(token)).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private MvcTestResult signIn(String email, String password) {
		return signInFrom(null, email, password);
	}

	private MvcTestResult signInFrom(String clientIp, String email, String password) {
		var request = this.mvc.post().uri("/api/accounts/sign-in").contentType(MediaType.APPLICATION_JSON).content("""
				{"email": "%s", "password": "%s"}
				""".formatted(email, password));
		return ((clientIp != null) ? request.header("X-Client-Ip", clientIp) : request).exchange();
	}

	private MvcTestResult refresh(Cookie cookie) {
		return this.mvc.post().uri("/api/accounts/auth/refresh").cookie(cookie).exchange();
	}

	private MvcTestResult getPlots(String token) {
		return this.mvc.get().uri("/api/farms/plots").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

	private MvcTestResult me(String token) {
		return this.mvc.get().uri("/api/accounts/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

	private static Cookie cookie(MvcTestResult result) {
		Cookie cookie = result.getResponse().getCookie(COOKIE);
		assertThat(cookie).isNotNull();
		return cookie;
	}

	private static String accessToken(MvcTestResult result) {
		try {
			return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
		}
		catch (java.io.UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static void assertWrongDetails(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(WRONG_DETAILS);
	}

	private static void assertSessionOver(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNAUTHORIZED");
	}

}
