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

/** Privacy controls (ATC-006): private by default, and one rule for every module. */
@IntegrationTest
@AutoConfigureMockMvc
class PrivacyApiTests {

	private static final String PRIVACY = "/api/accounts/me/privacy";

	private static final String EMAIL = "test.private@example.com";

	@Autowired
	private AccountsApi accountsApi;

	private AccountsTestClient client;

	private JdbcTemplate jdbc;

	private long farmer;

	@BeforeEach
	void setUp(@Autowired MockMvcTester mvc, @Autowired AccessTokenIssuer issuer, @Autowired JdbcTemplate jdbc) {
		this.jdbc = jdbc;
		this.client = new AccountsTestClient(mvc, issuer, jdbc);
		this.client.deleteAll();
		this.farmer = AccountsTestClient.idOf(this.client.post("/api/accounts/register", """
				{"fullName": "Test Farmer", "email": "%s", "password": "paddy2026field", "districtId": 4}
				""".formatted(EMAIL)));
		assertThat(this.client.send(HttpMethod.PUT, "/api/accounts/farmer-profile", """
				{"fullName": "Test Farmer", "profile": {"districtId": 4, "village": "Test Village",
				                                       "phone": "0771234567"}}
				""", this.farmer, "FARMER")).hasStatusOk();
	}

	@AfterEach
	void removeTestData() {
		this.client.deleteAll();
	}

	@Test
	void nothingIsSharedUntilTheUserChoosesIt() {
		MvcTestResult privacy = get(this.farmer);

		assertThat(privacy).hasStatusOk();
		assertThat(privacy).bodyJson().extractingPath("$.shareName").isEqualTo(false);
		assertThat(privacy).bodyJson().extractingPath("$.sharePhone").isEqualTo(false);
		assertThat(privacy).bodyJson().extractingPath("$.shareEmail").isEqualTo(false);
		assertThat(privacy).bodyJson().extractingPath("$.shareVillage").isEqualTo(false);
		assertThat(privacy).bodyJson().extractingPath("$.preview.name").isNull();
		assertThat(privacy).bodyJson().extractingPath("$.preview.phone").isNull();
		assertThat(this.accountsApi.findSharedContact(this.farmer)).isEqualTo(SharedContact.NOTHING);
	}

	@Test
	void onlyTheChosenDetailsAreShown() {
		MvcTestResult saved = save(this.farmer, true, true, false, true);

		assertThat(saved).hasStatusOk();
		assertThat(saved).bodyJson().extractingPath("$.preview.name").isEqualTo("Test Farmer");
		assertThat(saved).bodyJson().extractingPath("$.preview.phone").isEqualTo("+94771234567");
		assertThat(saved).bodyJson().extractingPath("$.preview.email").isNull();
		assertThat(saved).bodyJson().extractingPath("$.preview.village").isEqualTo("Test Village");
		assertThat(this.accountsApi.findSharedContact(this.farmer))
			.isEqualTo(new SharedContact("Test Farmer", "+94771234567", null, "Test Village"));
	}

	@Test
	void aChoiceCanBeTakenBack() {
		save(this.farmer, true, true, true, true);

		save(this.farmer, false, false, true, false);

		assertThat(this.accountsApi.findSharedContact(this.farmer))
			.isEqualTo(new SharedContact(null, null, EMAIL, null));
		assertThat(this.jdbc.queryForObject("select count(*) from privacy_settings", Integer.class)).isOne();
	}

	@Test
	void aBuyerSharesThePhoneOfTheBuyerProfile() {
		long buyer = AccountsTestClient.idOf(this.client.post("/api/accounts/register/buyer", """
				{"account": {"fullName": "Test Buyer", "email": "test.buyer@example.com", "password": "market2026day"},
				 "profile": {"districtId": 1, "phone": "071 222 3333"}}
				"""));

		save(buyer, false, true, false, true);

		assertThat(this.accountsApi.findSharedContact(buyer))
			.isEqualTo(new SharedContact(null, "+94712223333", null, null));
	}

	@Test
	void aBlockedOrUnknownAccountSharesNothing() {
		save(this.farmer, true, true, true, true);
		this.jdbc.update("update users set status = 'SUSPENDED' where id = ?", this.farmer);

		assertThat(this.accountsApi.findSharedContact(this.farmer)).isEqualTo(SharedContact.NOTHING);
		assertThat(this.accountsApi.findSharedContact(-1)).isEqualTo(SharedContact.NOTHING);
	}

	@Test
	void everyChoiceIsNeeded() {
		MvcTestResult result = this.client.send(HttpMethod.PUT, PRIVACY, """
				{"shareName": true}
				""", this.farmer, "FARMER");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.containsExactlyInAnyOrder("sharePhone", "shareEmail", "shareVillage");
	}

	@Test
	void everySignedInUserHasOwnChoicesButNobodyElse() {
		assertThat(this.client.send(HttpMethod.GET, PRIVACY, null, this.farmer, "OFFICER")).hasStatusOk();
		assertThat(this.client.mvc().get().uri(PRIVACY).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private MvcTestResult get(long userId) {
		return this.client.send(HttpMethod.GET, PRIVACY, null, userId, "FARMER");
	}

	private MvcTestResult save(long userId, boolean name, boolean phone, boolean email, boolean village) {
		return this.client.send(HttpMethod.PUT, PRIVACY, """
				{"shareName": %s, "sharePhone": %s, "shareEmail": %s, "shareVillage": %s}
				""".formatted(name, phone, email, village), userId, "FARMER");
	}

}
