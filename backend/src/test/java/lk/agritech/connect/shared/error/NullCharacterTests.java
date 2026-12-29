package lk.agritech.connect.shared.error;

import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PostgreSQL cannot save the null character. Nobody types one, only a program that looks
 * for weak places. It gets a normal 400, not a server error (ATC-100).
 */
@IntegrationTest
@AutoConfigureMockMvc
class NullCharacterTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Test
	void inTheTextOfARequest() {
		assertBadRequest(this.mvc.post()
			.uri("/api/accounts/password-reset/request")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\": \"a\\u0000b@example.com\"}")
			.exchange());
		assertBadRequest(this.mvc.post()
			.uri("/api/accounts/sign-in")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\": \"a\\u0000b@example.com\", \"password\": \"paddy2026field\"}")
			.exchange());
	}

	@ParameterizedTest
	@ValueSource(strings = { "action", "entity" })
	void inASearch(String parameter) {
		assertBadRequest(this.mvc.get()
			.uri("/api/admin/audit-logs")
			.param(parameter, "a\u0000b")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(1, Set.of("ADMIN")).value())
			.exchange());
	}

	private static void assertBadRequest(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isIn("BAD_REQUEST", "VALIDATION_FAILED");
	}

}
