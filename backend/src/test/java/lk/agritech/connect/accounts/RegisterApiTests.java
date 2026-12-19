package lk.agritech.connect.accounts;

import java.util.Map;

import lk.agritech.connect.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Farmer registration (ATC-001) from the outside: no token, the whole security filter
 * chain and a real database. Made-up people only (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
class RegisterApiTests {

	private static final String PATH = "/api/accounts/register";

	private static final String PASSWORD = "paddy2026field";

	private static final String GOOD = """
			{"fullName": "  Test Farmer One ", "email": " Test.Farmer@Example.COM ", "password": "paddy2026field",
			 "districtId": 4, "preferredLanguage": "EN"}
			""";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	@AfterEach
	void deleteUsers() {
		this.jdbc.update("delete from farmer_profiles");
		this.jdbc.update("delete from user_roles");
		this.jdbc.update("delete from users");
	}

	@Test
	void createsTheAccountWithoutAToken() {
		MvcTestResult result = register(GOOD);

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.fullName").isEqualTo("Test Farmer One");
		assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("test.farmer@example.com");
		assertThat(result).bodyJson().extractingPath("$.preferredLanguage").isEqualTo("EN");
		assertThat(result).bodyJson().extractingPath("$.roles[0]").isEqualTo("FARMER");
	}

	@Test
	void savesTheLanguageCodeInUpperCaseWhateverTheCaseSent() {
		MvcTestResult result = register(GOOD.replace("\"EN\"", "\"ta\""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.preferredLanguage").isEqualTo("TA");
		assertThat(this.jdbc.queryForObject("select preferred_language from users", String.class)).isEqualTo("TA");
	}

	@Test
	void savesTheUserRoleAndProfile() {
		register(GOOD);

		Map<String, Object> user = this.jdbc.queryForMap("select * from users");
		assertThat(user).containsEntry("email", "test.farmer@example.com")
			.containsEntry("status", "ACTIVE")
			.containsEntry("preferred_language", "EN");
		assertThat(this.jdbc.queryForObject(
				"select r.code from user_roles ur join roles r on r.id = ur.role_id where ur.user_id = ?", String.class,
				user.get("id")))
			.isEqualTo("FARMER");
		assertThat(this.jdbc.queryForObject("select district_id from farmer_profiles where user_id = ?", Integer.class,
				user.get("id")))
			.isEqualTo(4);
	}

	@Test
	void keepsOnlyABcryptHashOfThePassword() throws Exception {
		MvcTestResult result = register(GOOD);

		String hash = this.jdbc.queryForObject("select password_hash from users", String.class);
		assertThat(hash).startsWith("$2").doesNotContain(PASSWORD);
		assertThat(result.getResponse().getContentAsString()).doesNotContain(PASSWORD).doesNotContain(hash);
	}

	@Test
	void sinhalaIsTheLanguageWhenNoneIsGiven() {
		MvcTestResult result = register(GOOD.replace(", \"preferredLanguage\": \"EN\"", ""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.preferredLanguage").isEqualTo("SI");
	}

	@Test
	void theSameEmailInAnyCaseIs409() {
		register(GOOD);

		MvcTestResult result = register(GOOD.replace("Test.Farmer@Example.COM", "TEST.FARMER@example.com"));

		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("CONFLICT");
		assertThat(this.jdbc.queryForObject("select count(*) from users", Integer.class)).isOne();
	}

	@Test
	void listsEachBadFieldAndSavesNothing() {
		MvcTestResult result = register("""
				{"fullName": "", "email": "not-an-email", "password": "short", "preferredLanguage": "FR"}
				""");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
		assertThat(result).bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.contains("fullName", "email", "password", "districtId", "preferredLanguage");
		assertThat(this.jdbc.queryForObject("select count(*) from users", Integer.class)).isZero();
	}

	@Test
	void aPasswordNeedsALetterAndANumber() {
		MvcTestResult result = register(GOOD.replace(PASSWORD, "onlyletters"));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("password");
		assertThat(result).bodyJson()
			.extractingPath("$.errors[0].message")
			.isEqualTo("Use at least one letter and one number in the password.");
	}

	@Test
	void aPasswordLongerThan72BytesIsRefused() {
		// 40 Sinhala letters are 120 bytes in UTF-8, but only 40 characters
		String longPassword = "අ".repeat(40) + "1";
		MvcTestResult result = register(GOOD.replace(PASSWORD, longPassword));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("password");
	}

	@Test
	void aNameOfOnlySpacesIsRefused() {
		MvcTestResult result = register(GOOD.replace("  Test Farmer One ", " A "));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("fullName");
	}

	@Test
	void anUnknownDistrictIsAFieldError() {
		MvcTestResult result = register(GOOD.replace("\"districtId\": 4", "\"districtId\": 99"));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("districtId");
		assertThat(this.jdbc.queryForObject("select count(*) from users", Integer.class)).isZero();
	}

	@Test
	void theSignUpFormGetsEveryDistrictWithoutAToken() {
		MvcTestResult result = this.mvc.get().uri("/api/accounts/register/form-options").exchange();

		assertThat(result).hasStatus(HttpStatus.OK);
		assertThat(result).bodyJson().extractingPath("$.districts.length()").isEqualTo(25);
		assertThat(result).bodyJson().extractingPath("$.districts[3].nameEn").isEqualTo("Kandy");
		assertThat(result).bodyJson().extractingPath("$.districts[3].nameSi").isEqualTo("මහනුවර");
	}

	@Test
	void theSignUpListLeavesOutADeactivatedDistrict() {
		this.jdbc.update("update districts set is_active = false where id = 4");
		try {
			MvcTestResult result = this.mvc.get().uri("/api/accounts/register/form-options").exchange();

			assertThat(result).bodyJson().extractingPath("$.districts.length()").isEqualTo(24);
			assertThat(result).bodyJson().extractingPath("$.districts[*].nameEn").asArray().doesNotContain("Kandy");
		}
		finally {
			this.jdbc.update("update districts set is_active = true where id = 4");
		}
	}

	@Test
	void aNullByteInTheNameIs400NotAnInternalError() {
		MvcTestResult result = register(GOOD.replace("Test Farmer One", "Test\\u0000Farmer"));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("fullName");
		assertThat(this.jdbc.queryForObject("select count(*) from users", Integer.class)).isZero();
	}

	@Test
	void aDeactivatedDistrictIsNotOfferedAtSignUp() {
		this.jdbc.update("update districts set is_active = false where id = 4");
		try {
			MvcTestResult result = register(GOOD);

			assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
			assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("districtId");
		}
		finally {
			this.jdbc.update("update districts set is_active = true where id = 4");
		}
	}

	private MvcTestResult register(String body) {
		return this.mvc.post().uri(PATH).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
	}

}
