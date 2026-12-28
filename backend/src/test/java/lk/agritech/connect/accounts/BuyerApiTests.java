package lk.agritech.connect.accounts;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.audit.AuditTestRows;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** Sign-up, profile and verification of a buyer (ATC-007). Made-up people only. */
@IntegrationTest
@AutoConfigureMockMvc
class BuyerApiTests {

	private static final String PROFILE = "/api/accounts/buyer-profile";

	private static final String GOOD = """
			{"account": {"fullName": "Test Buyer", "email": "Test.Buyer@example.com", "password": "market2026day",
			             "preferredLanguage": "EN"},
			 "profile": {"businessName": " Test Traders ", "districtId": 1, "phone": "077 123-4567"}}
			""";

	private AccountsTestClient client;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp(@Autowired MockMvcTester mvc, @Autowired AccessTokenIssuer issuer, @Autowired JdbcTemplate jdbc) {
		this.jdbc = jdbc;
		this.client = new AccountsTestClient(mvc, issuer, jdbc);
		this.client.deleteAll();
	}

	@AfterEach
	void removeTestData() {
		this.client.deleteAll();
	}

	@Test
	void theNewAccountHasTheBuyerRoleAndAProfile() {
		MvcTestResult registered = register(GOOD);

		assertThat(registered).hasStatus(HttpStatus.CREATED);
		assertThat(registered).bodyJson().extractingPath("$.roles").asArray().containsExactly("BUYER");
		MvcTestResult profile = get(AccountsTestClient.idOf(registered));
		assertThat(profile).hasStatusOk();
		assertThat(profile).bodyJson().extractingPath("$.fullName").isEqualTo("Test Buyer");
		assertThat(profile).bodyJson().extractingPath("$.profile.businessName").isEqualTo("Test Traders");
		assertThat(profile).bodyJson().extractingPath("$.profile.phone").isEqualTo("+94771234567");
		assertThat(profile).bodyJson().extractingPath("$.verification.status").isEqualTo("NONE");
	}

	@Test
	void theBusinessNameAndPhoneAreOptional() {
		long buyer = AccountsTestClient.idOf(register(GOOD.replace(" Test Traders ", " ").replace("077 123-4567", "")));

		assertThat(get(buyer)).bodyJson().extractingPath("$.profile.businessName").isNull();
		assertThat(get(buyer)).bodyJson().extractingPath("$.profile.phone").isNull();
	}

	@Test
	void theProblemsNameTheFieldsOfTheForm() {
		MvcTestResult result = register(
				GOOD.replace("Test.Buyer@example.com", "no-email").replace("077 123-4567", "12345"));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.containsExactlyInAnyOrder("account.email", "profile.phone");

		MvcTestResult unknownDistrict = register(GOOD.replace("\"districtId\": 1", "\"districtId\": 99"));
		assertThat(unknownDistrict).bodyJson().extractingPath("$.errors[0].field").isEqualTo("profile.districtId");
		assertThat(this.jdbc.queryForObject("select count(*) from users", Integer.class)).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "0771234567", "+94771234567", "0094 77 123 4567", "+94 77-123-4567" })
	void aPhoneNumberCanBeWrittenInManyWays(String phone) {
		long buyer = AccountsTestClient.idOf(register(GOOD.replace("077 123-4567", phone)));

		assertThat(get(buyer)).bodyJson().extractingPath("$.profile.phone").isEqualTo("+94771234567");
	}

	@Test
	void theProfileCanBeChanged() {
		long buyer = AccountsTestClient.idOf(register(GOOD));

		MvcTestResult saved = save(buyer, "New Name", "Other Traders", 4);

		assertThat(saved).hasStatusOk();
		assertThat(saved).bodyJson().extractingPath("$.fullName").isEqualTo("New Name");
		assertThat(saved).bodyJson().extractingPath("$.profile.districtId").isEqualTo(4);
		assertThat(save(buyer, "New Name", "Other Traders", 99)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void aBuyerAsksForVerificationOnce() {
		long buyer = AccountsTestClient.idOf(register(GOOD));

		MvcTestResult asked = ask(buyer);
		assertThat(asked).hasStatus(HttpStatus.CREATED);
		assertThat(asked).bodyJson().extractingPath("$.verification.status").isEqualTo("PENDING");
		assertThat(ask(buyer)).hasStatus(HttpStatus.CONFLICT);

		decide("REJECTED");
		assertThat(get(buyer)).bodyJson().extractingPath("$.verification.reason").isEqualTo("Test reason");
		assertThat(ask(buyer)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void aVerifiedBuyerWhoChangesTheNameIsNotVerifiedAnyMore() {
		long buyer = AccountsTestClient.idOf(register(GOOD));
		ask(buyer);
		decide("APPROVED");

		assertThat(save(buyer, "Test Buyer", "Test Traders", 4)).bodyJson()
			.extractingPath("$.verification.status")
			.isEqualTo("APPROVED");
		assertThat(save(buyer, "Test Buyer", "Famous Traders", 4)).bodyJson()
			.extractingPath("$.verification.status")
			.isEqualTo("REMOVED");
		Long request = this.jdbc.queryForObject("select id from verification_requests", Long.class);
		assertThat(new AuditTestRows(this.jdbc).of("verification_requests", request)).singleElement()
			.satisfies((row) -> {
				assertThat(row.actorId()).isEqualTo(buyer);
				assertThat(row.action()).isEqualTo("VERIFICATION_REMOVED");
			});
		assertThat(ask(buyer)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void anotherPhoneNumberTakesTheBadge() {
		long buyer = AccountsTestClient.idOf(register(GOOD));
		ask(buyer);
		decide("APPROVED");

		assertThat(save(buyer, "Test Buyer", "Test Traders", 4, "071 222 3333")).bodyJson()
			.extractingPath("$.verification.status")
			.isEqualTo("REMOVED");
	}

	@Test
	void askingNeedsAPhoneNumber() {
		long buyer = AccountsTestClient.idOf(register(GOOD));
		save(buyer, "Test Buyer", "Test Traders", 4, "");

		MvcTestResult asked = ask(buyer);

		assertThat(asked).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(asked).bodyJson().extractingPath("$.errors[0].field").isEqualTo("profile.phone");
	}

	@Test
	void aNewNameWhileWaitingMakesANewRequest() {
		long buyer = AccountsTestClient.idOf(register(GOOD));
		ask(buyer);
		Long before = this.jdbc.queryForObject("select id from verification_requests", Long.class);

		assertThat(save(buyer, "Test Buyer", "Famous Traders", 1)).bodyJson()
			.extractingPath("$.verification.status")
			.isEqualTo("PENDING");

		assertThat(this.jdbc.queryForObject("select id from verification_requests", Long.class)).isGreaterThan(before);
	}

	/** An administrator can give the role to an account that has no profile. */
	@Test
	void aBuyerWithoutAProfileCanSaveOne() {
		long user = AccountsTestClient.idOf(register(GOOD));
		this.jdbc.update("delete from buyer_profiles");

		assertThat(get(user)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(ask(user)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(save(user, "Test Buyer", "Test Traders", 4)).hasStatusOk();
		assertThat(get(user)).hasStatusOk();
	}

	@Test
	void theSameEmailIs409AlsoForAnotherRole() {
		register(GOOD);

		MvcTestResult farmer = this.client.post("/api/accounts/register", """
				{"fullName": "Test Farmer", "email": "test.buyer@example.com", "password": "paddy2026field",
				 "districtId": 4}
				""");

		assertThat(farmer).hasStatus(HttpStatus.CONFLICT);
	}

	private MvcTestResult register(String body) {
		return this.client.post("/api/accounts/register/buyer", body);
	}

	private MvcTestResult get(long buyer) {
		return this.client.send(HttpMethod.GET, PROFILE, null, buyer, "BUYER");
	}

	private MvcTestResult save(long buyer, String name, String businessName, int districtId) {
		return save(buyer, name, businessName, districtId, "077 123 4567");
	}

	private MvcTestResult save(long buyer, String name, String businessName, int districtId, String phone) {
		return this.client.send(HttpMethod.PUT, PROFILE, """
				{"fullName": "%s", "profile": {"businessName": "%s", "districtId": %d, "phone": "%s"}}
				""".formatted(name, businessName, districtId, phone), buyer, "BUYER");
	}

	private MvcTestResult ask(long buyer) {
		return this.client.send(HttpMethod.POST, PROFILE + "/verification-request", null, buyer, "BUYER");
	}

	private void decide(String status) {
		this.jdbc.update("""
				update verification_requests set status = ?, reason = 'Test reason', decided_at = now()
				where status = 'PENDING'
				""", status);
	}

}
