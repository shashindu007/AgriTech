package lk.agritech.connect.accounts;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A forgotten password (ATC-003) from the outside, without an access token. The email
 * itself is checked in {@code PasswordResetServiceTests}; here a code with a known hash
 * stands in for the link. Made-up people only (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
class PasswordResetApiTests {

	private static final String EMAIL = "test.reset@example.com";

	private static final String OLD_PASSWORD = "paddy2026field";

	private static final String NEW_PASSWORD = "chilli2027garden";

	private static final String CODE = "test-code-not-a-real-link-0123456789abcdef";

	private static final String LINK_NOT_VALID = "This link no longer works. Ask for a new one.";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private StringRedisTemplate redis;

	@Autowired
	private RateLimiter limiter;

	private long userId;

	@BeforeEach
	void createTheFarmer() {
		cleanUp();
		assertThat(this.mvc.post().uri("/api/accounts/register").contentType(MediaType.APPLICATION_JSON).content("""
				{"fullName": "Test Farmer", "email": "%s", "password": "%s", "districtId": 4}
				""".formatted(EMAIL, OLD_PASSWORD)).exchange()).hasStatus(HttpStatus.CREATED);
		this.userId = this.jdbc.queryForObject("select id from users where email = ?", Long.class, EMAIL);
	}

	@AfterEach
	void cleanUp() {
		this.jdbc.update("delete from verification_codes");
		this.jdbc.update("delete from sessions");
		this.jdbc.update("delete from farmer_profiles");
		this.jdbc.update("delete from user_roles");
		this.jdbc.update("delete from users");
		LimitCounts.clear(this.limiter, this.redis, "sign-in");
	}

	@Test
	void everyEmailGetsTheSameAnswerButOnlyAnAccountGetsALink() throws Exception {
		MvcTestResult known = askForLink(" Test.Reset@Example.COM ");
		MvcTestResult unknown = askForLink("nobody@example.com");

		assertThat(known).hasStatus(HttpStatus.ACCEPTED);
		assertThat(unknown).hasStatus(HttpStatus.ACCEPTED);
		assertThat(known.getResponse().getContentAsString()).isEqualTo(unknown.getResponse().getContentAsString());
		assertThat(this.jdbc.queryForObject("""
				select count(*) from verification_codes
				where user_id = ? and purpose = 'PASSWORD_RESET' and used_at is null
				  and expires_at between now() + interval '29 minutes' and now() + interval '30 minutes'
				""", Integer.class, this.userId)).isOne();
		assertThat(this.jdbc.queryForObject("select code_hash from verification_codes", String.class)).hasSize(64);
	}

	@Test
	void aBlockedAccountGetsNoLink() {
		this.jdbc.update("update users set status = 'SUSPENDED'");

		assertThat(askForLink(EMAIL)).hasStatus(HttpStatus.ACCEPTED);

		assertThat(codes()).isZero();
	}

	@Test
	void anAccountGetsAtMostThreeLinksAnHour() {
		for (int i = 0; i < 5; i++) {
			assertThat(askForLink(EMAIL)).hasStatus(HttpStatus.ACCEPTED);
		}

		assertThat(codes()).isEqualTo(3);
		// Links of more than an hour ago do not count
		this.jdbc.update("update verification_codes set created_at = created_at - interval '61 minutes', "
				+ "expires_at = expires_at - interval '61 minutes'");
		assertThat(askForLink(EMAIL)).hasStatus(HttpStatus.ACCEPTED);
		assertThat(codes()).isEqualTo(4);
	}

	@Test
	void aWrongEmailIsA400() {
		MvcTestResult result = askForLink("not-an-email");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("email");
	}

	@Test
	void theLinkChangesThePasswordAndEndsEverySession() {
		Cookie session = signIn(OLD_PASSWORD).getResponse().getCookie("agritech_refresh");
		saveCode(CODE, "30 minutes");

		assertThat(choose(CODE, NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(signIn(OLD_PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(signIn(NEW_PASSWORD)).hasStatusOk();
		assertThat(this.mvc.post().uri("/api/accounts/auth/refresh").cookie(session).exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aLinkWorksOnceAndEndsTheOtherLinksToo() {
		saveCode(CODE, "30 minutes");
		saveCode(CODE + "-older", "20 minutes");

		assertThat(choose(CODE, NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);

		assertLinkNotValid(choose(CODE, "another2028try"));
		assertLinkNotValid(choose(CODE + "-older", "another2028try"));
		assertThat(signIn(NEW_PASSWORD)).hasStatusOk();
	}

	@Test
	void anOldOrUnknownLinkChangesNothing() {
		saveCode(CODE, "-1 minute");

		assertLinkNotValid(choose(CODE, NEW_PASSWORD));
		assertLinkNotValid(choose("made-up", NEW_PASSWORD));

		assertThat(signIn(OLD_PASSWORD)).hasStatusOk();
	}

	@Test
	void theLinkOfABlockedAccountChangesNothing() {
		saveCode(CODE, "30 minutes");
		this.jdbc.update("update users set status = 'SUSPENDED'");

		assertLinkNotValid(choose(CODE, NEW_PASSWORD));
	}

	@Test
	void theNewPasswordFollowsTheSignUpRules() {
		saveCode(CODE, "30 minutes");

		MvcTestResult noNumber = choose(CODE, "onlyletters");
		MvcTestResult tooManyBytes = choose(CODE, "ගොවිතැන1".repeat(4));

		assertThat(noNumber).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(noNumber).bodyJson().extractingPath("$.errors[0].field").isEqualTo("newPassword");
		assertThat(tooManyBytes).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(tooManyBytes).bodyJson().extractingPath("$.errors[0].field").isEqualTo("newPassword");
		// The link still works for a better password
		assertThat(choose(CODE, NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
	}

	private MvcTestResult askForLink(String email) {
		return this.mvc.post()
			.uri("/api/accounts/password-reset/request")
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"email": "%s"}
					""".formatted(email))
			.exchange();
	}

	private MvcTestResult choose(String code, String password) {
		return this.mvc.post()
			.uri("/api/accounts/password-reset/confirm")
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"token": "%s", "newPassword": "%s"}
					""".formatted(code, password))
			.exchange();
	}

	private MvcTestResult signIn(String password) {
		return this.mvc.post().uri("/api/accounts/sign-in").contentType(MediaType.APPLICATION_JSON).content("""
				{"email": "%s", "password": "%s"}
				""".formatted(EMAIL, password)).exchange();
	}

	/**
	 * A code as the link would carry it, valid for this long from now (made 30 minutes
	 * before its end).
	 */
	private void saveCode(String code, String validFor) {
		this.jdbc.update("""
				insert into verification_codes (user_id, purpose, code_hash, created_at, expires_at)
				values (?, 'PASSWORD_RESET', ?, now() + cast(? as interval) - interval '30 minutes',
				        now() + cast(? as interval))
				""", this.userId, sha256(code), validFor, validFor);
	}

	private int codes() {
		return this.jdbc.queryForObject("select count(*) from verification_codes", Integer.class);
	}

	private static void assertLinkNotValid(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(LINK_NOT_VALID);
	}

	private static String sha256(String value) {
		try {
			return HexFormat.of()
				.formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
