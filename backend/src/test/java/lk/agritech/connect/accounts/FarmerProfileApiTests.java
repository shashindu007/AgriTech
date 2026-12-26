package lk.agritech.connect.accounts;

import java.time.LocalDate;
import java.time.ZoneId;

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

/** A farmer's own profile (ATC-004). Made-up people only. */
@IntegrationTest
@AutoConfigureMockMvc
class FarmerProfileApiTests {

	private static final String PROFILE = "/api/accounts/farmer-profile";

	private static final String FULL = """
			{"fullName": " Test Farmer Two ",
			 "profile": {"districtId": 7, "village": " Test Village ", "phone": "077 123-4567",
			             "farmingSince": 2010, "about": "Paddy and vegetables."}}
			""";

	private AccountsTestClient client;

	private JdbcTemplate jdbc;

	private long farmer;

	@BeforeEach
	void setUp(@Autowired MockMvcTester mvc, @Autowired AccessTokenIssuer issuer, @Autowired JdbcTemplate jdbc) {
		this.jdbc = jdbc;
		this.client = new AccountsTestClient(mvc, issuer, jdbc);
		this.client.deleteAll();
		MvcTestResult registered = this.client.post("/api/accounts/register", """
				{"fullName": "Test Farmer", "email": "test.farmer@example.com", "password": "paddy2026field",
				 "districtId": 4}
				""");
		assertThat(registered).hasStatus(HttpStatus.CREATED);
		this.farmer = AccountsTestClient.idOf(registered);
	}

	@AfterEach
	void removeTestData() {
		this.client.deleteAll();
	}

	@Test
	void aNewFarmerHasOnlyTheDistrictOfTheSignUp() {
		MvcTestResult profile = get();

		assertThat(profile).hasStatusOk();
		assertThat(profile).bodyJson().extractingPath("$.fullName").isEqualTo("Test Farmer");
		assertThat(profile).bodyJson().extractingPath("$.profile.districtId").isEqualTo(4);
		assertThat(profile).bodyJson().extractingPath("$.profile.village").isNull();
		assertThat(profile).bodyJson().extractingPath("$.profile.phone").isNull();
	}

	@Test
	void theProfileCanBeChangedWithTheNameOfTheAccount() {
		MvcTestResult saved = save(FULL);

		assertThat(saved).hasStatusOk();
		assertThat(saved).bodyJson().extractingPath("$.fullName").isEqualTo("Test Farmer Two");
		assertThat(saved).bodyJson().extractingPath("$.profile.districtId").isEqualTo(7);
		assertThat(saved).bodyJson().extractingPath("$.profile.village").isEqualTo("Test Village");
		assertThat(saved).bodyJson().extractingPath("$.profile.phone").isEqualTo("+94771234567");
		assertThat(saved).bodyJson().extractingPath("$.profile.farmingSince").isEqualTo(2010);
		assertThat(get()).bodyJson().extractingPath("$.profile.about").isEqualTo("Paddy and vegetables.");
		assertThat(this.jdbc.queryForObject("select full_name from users where id = ?", String.class, this.farmer))
			.isEqualTo("Test Farmer Two");
	}

	@Test
	void emptyOptionalFieldsAreSavedAsNothing() {
		save(FULL);

		MvcTestResult saved = save("""
				{"fullName": "Test Farmer", "profile": {"districtId": 4, "village": " ", "phone": "", "about": ""}}
				""");

		assertThat(saved).hasStatusOk();
		assertThat(saved).bodyJson().extractingPath("$.profile.village").isNull();
		assertThat(saved).bodyJson().extractingPath("$.profile.phone").isNull();
		assertThat(saved).bodyJson().extractingPath("$.profile.farmingSince").isNull();
		assertThat(saved).bodyJson().extractingPath("$.profile.about").isNull();
	}

	@Test
	void theResponseHoldsNoAccountSecrets() throws Exception {
		String body = get().getResponse().getContentAsString();

		assertThat(body).doesNotContain("password", "email", "status", "roles", "test.farmer@example.com");
	}

	@Test
	void theProblemsNameTheFieldsOfTheForm() {
		int nextYear = LocalDate.now(ZoneId.of("Asia/Colombo")).getYear() + 1;

		MvcTestResult wrong = save("""
				{"fullName": "T", "profile": {"districtId": 4, "phone": "12345", "farmingSince": 1900,
				                              "about": "%s"}}
				""".formatted("x".repeat(501)));
		MvcTestResult future = save("""
				{"fullName": "Test Farmer", "profile": {"districtId": 999, "farmingSince": %d}}
				""".formatted(nextYear));

		assertThat(wrong).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(wrong).bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.containsExactlyInAnyOrder("fullName", "profile.phone", "profile.farmingSince", "profile.about");
		assertThat(future).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(future).bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.containsExactlyInAnyOrder("profile.districtId", "profile.farmingSince");
	}

	@Test
	void aFarmerWithoutAProfileCanSaveOne() {
		this.jdbc.update("delete from farmer_profiles");

		assertThat(get()).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(save(FULL)).hasStatusOk();
		assertThat(get()).bodyJson().extractingPath("$.profile.districtId").isEqualTo(7);
	}

	@Test
	void onlyAFarmerUsesIt() {
		assertThat(this.client.send(HttpMethod.GET, PROFILE, null, this.farmer, "BUYER"))
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(this.client.mvc().get().uri(PROFILE).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private MvcTestResult get() {
		return this.client.send(HttpMethod.GET, PROFILE, null, this.farmer, "FARMER");
	}

	private MvcTestResult save(String body) {
		return this.client.send(HttpMethod.PUT, PROFILE, body, this.farmer, "FARMER");
	}

}
