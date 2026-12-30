package lk.agritech.connect.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import javax.crypto.spec.SecretKeySpec;

import lk.agritech.connect.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The whole filter chain: which paths are public, and that every kind of bad token gets
 * the same 401 answer.
 */
@IntegrationTest
@AutoConfigureMockMvc
class SecurityTests {

	private static final String PROTECTED_PATH = "/api/farms/plots";

	private static final SecureRandom RANDOM = new SecureRandom();

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JwtEncoder encoder;

	@Test
	void noTokenIs401() {
		assertUnauthorized(this.mvc.get().uri(PROTECTED_PATH).exchange());
	}

	@Test
	void brokenTokenIs401() {
		assertUnauthorized(withToken("not-a-jwt"));
	}

	@Test
	void tokenSignedWithAnotherKeyIs401() {
		byte[] otherKey = new byte[32];
		RANDOM.nextBytes(otherKey);
		JwtEncoder otherEncoder = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(otherKey, "HmacSHA256"))
			.algorithm(JwtConfig.ALGORITHM)
			.build();

		assertUnauthorized(withToken(encode(otherEncoder, "agritech-connect", Instant.now().plusSeconds(600))));
	}

	@Test
	void expiredTokenIs401() {
		assertUnauthorized(withToken(encode(this.encoder, "agritech-connect", Instant.now().minusSeconds(300))));
	}

	@Test
	void tokenFromAnotherIssuerIs401() {
		assertUnauthorized(withToken(encode(this.encoder, "someone-else", Instant.now().plusSeconds(600))));
	}

	@Test
	void validTokenGetsPastSecurity() {
		String token = this.issuer.issue(1, Set.of("FARMER")).value();

		// A farmer with no farms gets past security to an empty plot list (ATC-010)
		assertThat(withToken(token)).hasStatus(HttpStatus.OK);
	}

	@Test
	void registerAndSignInArePublic() {
		// "Public" means the request gets past security without a token: both answer 400
		// for a missing body (ATC-001, ATC-002)
		assertThat(this.mvc.post().uri("/api/accounts/register").exchange()).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(this.mvc.post().uri("/api/accounts/sign-in").exchange()).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void signOutWorksWithoutAnAccessToken() {
		// The access token may already be expired; the refresh cookie decides (ATC-002)
		assertThat(this.mvc.post().uri("/api/accounts/auth/sign-out").exchange()).hasStatus(HttpStatus.NO_CONTENT);
	}

	@Test
	void onlyReadingTheSignUpListsIsPublic() {
		assertThat(this.mvc.get().uri("/api/accounts/register/form-options").exchange()).hasStatusOk();
		// Other methods on the same path, and other accounts paths, still need a token
		assertUnauthorized(this.mvc.post().uri("/api/accounts/register/form-options").exchange());
		assertUnauthorized(this.mvc.get().uri("/api/accounts/me").exchange());
	}

	@Test
	void apiDocsAndHealthArePublic() {
		assertThat(this.mvc.get().uri("/v3/api-docs").exchange()).hasStatusOk();
		assertThat(this.mvc.get().uri("/health").exchange()).hasStatusOk();
	}

	@Test
	void actuatorIsClosedOnThePublicPort() {
		assertUnauthorized(this.mvc.get().uri("/actuator/prometheus").exchange());
		assertUnauthorized(this.mvc.get().uri("/actuator/health").exchange());
	}

	@Test
	void everyAnswerHasTheSafetyHeaders() {
		for (MvcTestResult result : List.of(this.mvc.get().uri(PROTECTED_PATH).exchange(),
				this.mvc.get().uri("/health").exchange(), withToken(this.issuer.issue(1, Set.of("FARMER")).value()))) {
			assertThat(result).headers()
				.hasValue("Content-Security-Policy", SecurityConfig.CONTENT_POLICY)
				.hasValue("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains")
				.hasValue("X-Content-Type-Options", "nosniff")
				.hasValue("X-Frame-Options", "DENY")
				.hasValue("Referrer-Policy", "no-referrer")
				.hasValue("Permissions-Policy", SecurityConfig.PERMISSIONS_POLICY);
		}
	}

	@Test
	void theApiTestPageMayRunItsScripts() {
		assertThat(this.mvc.get().uri("/swagger-ui/index.html").exchange()).hasStatusOk()
			.headers()
			.doesNotContainHeader("Content-Security-Policy");
	}

	@Test
	void doesNotCreateASession() {
		String token = this.issuer.issue(1, Set.of("FARMER")).value();

		MvcTestResult result = withToken(token);

		assertThat(result.getRequest().getSession(false)).isNull();
		assertThat(result.getResponse().getCookie("JSESSIONID")).isNull();
	}

	private MvcTestResult withToken(String token) {
		return this.mvc.get().uri(PROTECTED_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

	private static String encode(JwtEncoder encoder, String issuer, Instant expiresAt) {
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(issuer)
			.subject("1")
			.issuedAt(expiresAt.minusSeconds(900))
			.expiresAt(expiresAt)
			.claim("roles", List.of("FARMER"))
			.build();
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(JwtConfig.ALGORITHM).build(), claims))
			.getTokenValue();
	}

	private static void assertUnauthorized(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNAUTHORIZED");
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(ProblemAuthenticationEntryPoint.DETAIL);
	}

}
