package lk.agritech.connect.accounts;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** The language saved on the account (ATC-005). Made-up people only. */
@IntegrationTest
@AutoConfigureMockMvc
class LanguageApiTests {

	private static final String LANGUAGE = "/api/accounts/me/language";

	private static final String EMAIL = "test.language@example.com";

	private static final String PASSWORD = "paddy2026field";

	private AccountsTestClient client;

	private JdbcTemplate jdbc;

	private long farmer;

	@BeforeEach
	void setUp(@Autowired MockMvcTester mvc, @Autowired AccessTokenIssuer issuer, @Autowired JdbcTemplate jdbc) {
		this.jdbc = jdbc;
		this.client = new AccountsTestClient(mvc, issuer, jdbc);
		this.client.deleteAll();
		this.farmer = AccountsTestClient.idOf(this.client.post("/api/accounts/register", """
				{"fullName": "Test Farmer", "email": "%s", "password": "%s", "districtId": 4}
				""".formatted(EMAIL, PASSWORD)));
	}

	@AfterEach
	void removeTestData() {
		this.client.deleteAll();
		this.jdbc.update("delete from sessions");
	}

	@Test
	void aNewAccountIsInSinhala() {
		assertThat(signIn()).bodyJson().extractingPath("$.user.preferredLanguage").isEqualTo("SI");
	}

	@Test
	void theChosenLanguageComesBackAtTheNextSignIn() {
		MvcTestResult saved = save("en");

		assertThat(saved).hasStatusOk();
		assertThat(saved).bodyJson().extractingPath("$.preferredLanguage").isEqualTo("EN");
		assertThat(saved).bodyJson().extractingPath("$.roles[0]").isEqualTo("FARMER");
		assertThat(signIn()).bodyJson().extractingPath("$.user.preferredLanguage").isEqualTo("EN");
		assertThat(me()).bodyJson().extractingPath("$.preferredLanguage").isEqualTo("EN");
	}

	@Test
	void tamilIsSavedEvenThoughTheWebsiteShowsEnglishForNow() {
		assertThat(save("TA")).bodyJson().extractingPath("$.preferredLanguage").isEqualTo("TA");
	}

	@Test
	void anotherLanguageIsRefused() {
		for (String wrong : new String[] { "FR", "", "SIN" }) {
			MvcTestResult result = save(wrong);

			assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
			assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("language");
		}
		assertThat(this.client.send(HttpMethod.PUT, LANGUAGE, "{}", this.farmer, "FARMER"))
			.hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(this.jdbc.queryForObject("select preferred_language from users where id = ?", String.class,
				this.farmer))
			.isEqualTo("SI");
	}

	@Test
	void aBlockedAccountCannotChangeIt() {
		this.jdbc.update("update users set status = 'SUSPENDED' where id = ?", this.farmer);

		assertThat(save("EN")).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.jdbc.queryForObject("select preferred_language from users where id = ?", String.class,
				this.farmer))
			.isEqualTo("SI");
	}

	@Test
	void onlyTheSignedInUserChangesTheirOwn() {
		assertThat(this.client.mvc().put().uri(LANGUAGE).contentType("application/json").content("""
				{"language": "EN"}
				""").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private MvcTestResult save(String language) {
		return this.client.send(HttpMethod.PUT, LANGUAGE, """
				{"language": "%s"}
				""".formatted(language), this.farmer, "FARMER");
	}

	private MvcTestResult signIn() {
		return this.client.post("/api/accounts/sign-in", """
				{"email": "%s", "password": "%s"}
				""".formatted(EMAIL, PASSWORD));
	}

	private MvcTestResult me() {
		return this.client.send(HttpMethod.GET, "/api/accounts/me", null, this.farmer, "FARMER");
	}

}
