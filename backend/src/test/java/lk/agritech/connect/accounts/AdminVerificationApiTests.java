package lk.agritech.connect.accounts;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.accounts.events.VerificationRemoved;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The verification screens of administrators (ATC-090, ATC-091): the queues, the
 * decisions and removing a badge. Made-up people only.
 */
@IntegrationTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class AdminVerificationApiTests {

	private static final String PATH = "/api/admin/verifications";

	private static final String WAITING = PATH + "?type=DEALER_OFFICER";

	private static final String REASON = """
			{"reason": "Number not found"}
			""";

	private AccountsTestClient client;

	private JdbcTemplate jdbc;

	private long admin;

	@Autowired
	private ApplicationEvents events;

	@BeforeEach
	void setUp(@Autowired MockMvcTester mvc, @Autowired AccessTokenIssuer issuer, @Autowired JdbcTemplate jdbc) {
		this.jdbc = jdbc;
		this.client = new AccountsTestClient(mvc, issuer, jdbc);
		this.client.deleteAll();
		this.admin = this.jdbc.queryForObject("""
				insert into users (full_name, email, password_hash, preferred_language)
				values ('Test Admin', 'admin@example.com', 'x', 'EN') returning id
				""", Long.class);
	}

	@AfterEach
	void removeTestData() {
		this.jdbc.update("delete from notifications");
		this.client.deleteAll();
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "DEALER", "OFFICER" })
	void onlyAdministratorsUseTheQueue(String role) {
		assertThat(send(HttpMethod.GET, WAITING, null, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.GET, PATH + "/counts", null, role)).hasStatus(HttpStatus.FORBIDDEN);
		for (String action : new String[] { "/1/approve", "/1/reject", "/1/remove" }) {
			assertThat(send(HttpMethod.POST, PATH + action, REASON, role)).hasStatus(HttpStatus.FORBIDDEN);
		}
	}

	@Test
	void theQueueShowsTheDetailsAndTheCounts() {
		long dealer = registerDealer();
		registerBuyerWhoAsks();

		MvcTestResult queue = get(WAITING);

		assertThat(queue).hasStatusOk();
		assertThat(queue).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
		assertThat(queue).bodyJson().extractingPath("$.items[0].role").isEqualTo("DEALER");
		assertThat(queue).bodyJson().extractingPath("$.items[0].fullName").isEqualTo("Test Person");
		assertThat(queue).bodyJson().extractingPath("$.items[0].registrationNumber").isEqualTo("TEST-REG-1");
		assertThat(queue).bodyJson().extractingPath("$.items[0].own").isEqualTo(false);
		assertThat(get(PATH + "?type=BUYER")).bodyJson().extractingPath("$.items[0].role").isEqualTo("BUYER");
		assertThat(get(PATH + "/counts")).bodyJson().extractingPath("$.dealersAndOfficers").isEqualTo(1);
		assertThat(get(PATH + "/counts")).bodyJson().extractingPath("$.buyers").isEqualTo(1);
		assertThat(roles(dealer)).isZero();
	}

	@Test
	void approvingGivesTheRoleAndMovesTheRequestToTheVerifiedList() {
		long dealer = registerDealer();
		long request = requestOf(dealer);

		assertThat(decide(request, "approve", null)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(roles(dealer)).isOne();
		assertThat(get(WAITING)).bodyJson().extractingPath("$.items").asArray().isEmpty();
		assertThat(get(WAITING + "&status=APPROVED")).bodyJson()
			.extractingPath("$.items[0].id")
			.isEqualTo((int) request);
		assertThat(decide(request, "reject", REASON)).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void refusingNeedsAReason() {
		long request = requestOf(registerDealer());

		assertThat(decide(request, "reject", """
				{"reason": " "}
				""")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(decide(request, "reject", REASON)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(decide(999_999, "approve", null)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void anAdministratorCannotDecideTheirOwnRequest() {
		long dealer = registerDealer();
		long request = requestOf(dealer);

		assertThat(this.client.send(HttpMethod.GET, WAITING, null, dealer, "ADMIN")).bodyJson()
			.extractingPath("$.items[0].own")
			.isEqualTo(true);
		assertThat(this.client.send(HttpMethod.POST, PATH + "/" + request + "/approve", null, dealer, "ADMIN"))
			.hasStatus(HttpStatus.CONFLICT);
		assertThat(roles(dealer)).isZero();
	}

	@Test
	void removingADealerBadgeAlsoTakesTheRole() {
		long dealer = registerDealer();
		long request = requestOf(dealer);
		decide(request, "approve", null);

		assertThat(decide(request, "remove", REASON)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(roles(dealer)).isZero();
		assertThat(this.client.send(HttpMethod.GET, "/api/accounts/application", null, dealer)).bodyJson()
			.extractingPath("$.verification.reason")
			.isEqualTo("Number not found");
		assertThat(this.events.stream(VerificationRemoved.class))
			.containsExactly(new VerificationRemoved(request, dealer, "DEALER", "Number not found"));
		assertThat(new AuditTestRows(this.jdbc).of("verification_requests", request))
			.extracting(AuditTestRows.Row::action, AuditTestRows.Row::reason)
			.last()
			.hasToString("(\"VERIFICATION_REMOVED\", \"Number not found\")");
		assertThat(decide(request, "remove", REASON)).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void removingABuyerBadgeKeepsTheBuyerRole() {
		long buyer = registerBuyerWhoAsks();
		long request = requestOf(buyer);
		decide(request, "approve", null);

		assertThat(decide(request, "remove", REASON)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(roles(buyer)).isOne();
		assertThat(get(PATH + "?type=BUYER&status=APPROVED")).bodyJson().extractingPath("$.items").asArray().isEmpty();
	}

	@Test
	void aFarmerWaitsInTheirOwnQueueAndKeepsTheRoleWhenTheBadgeIsRemoved() {
		long farmer = registerFarmerWhoAsks();
		long request = requestOf(farmer);
		this.jdbc.update(
				"""
								insert into sessions (user_id, family_id, token_hash, created_at, expires_at, family_expires_at)
						values (?, gen_random_uuid(), repeat('a', 64), now(), now() + interval '1 day', now() + interval '2 days')
								""",
				farmer);

		MvcTestResult queue = get(PATH + "?type=FARMER");
		assertThat(queue).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
		assertThat(queue).bodyJson().extractingPath("$.items[0].role").isEqualTo("FARMER");
		assertThat(queue).bodyJson().extractingPath("$.items[0].districtId").isEqualTo(4);
		assertThat(queue).bodyJson().extractingPath("$.items[0].phone").isEqualTo("+94771234567");
		assertThat(queue).bodyJson().extractingPath("$.items[0].village").isEqualTo("Test Village");
		assertThat(queue).bodyJson().extractingPath("$.items[0].farmingSince").isEqualTo(2010);
		assertThat(get(PATH + "/counts")).bodyJson().extractingPath("$.farmers").isEqualTo(1);

		assertThat(decide(request, "approve", null)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(decide(request, "remove", REASON)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(roles(farmer)).isOne();
		assertThat(this.jdbc.queryForObject("select count(*) from sessions where user_id = ? and ended_at is null",
				Integer.class, farmer))
			.isOne();
		assertThat(this.client.send(HttpMethod.GET, "/api/accounts/farmer-profile", null, farmer, "FARMER")).bodyJson()
			.extractingPath("$.verification.reason")
			.isEqualTo("Number not found");
	}

	private long registerFarmerWhoAsks() {
		long farmer = AccountsTestClient.idOf(this.client.post("/api/accounts/register", """
				{"fullName": "Test Farmer", "email": "farmer@example.com", "password": "paddy2026field",
				 "districtId": 4}
				"""));
		this.client.send(HttpMethod.PUT, "/api/accounts/farmer-profile", """
				{"fullName": "Test Farmer",
				 "profile": {"districtId": 4, "village": "Test Village", "phone": "0771234567", "farmingSince": 2010}}
				""", farmer, "FARMER");
		assertThat(this.client.send(HttpMethod.POST, "/api/accounts/farmer-profile/verification-request", null, farmer,
				"FARMER"))
			.hasStatus(HttpStatus.CREATED);
		return farmer;
	}

	@Test
	void aBuyerWithoutAPhoneNumberCannotBeApproved() {
		long buyer = registerBuyerWhoAsks();
		this.jdbc.update("update buyer_profiles set contact_phone = null where user_id = ?", buyer);

		assertThat(decide(requestOf(buyer), "approve", null)).hasStatus(HttpStatus.CONFLICT);
		assertThat(decide(requestOf(buyer), "reject", REASON)).hasStatus(HttpStatus.NO_CONTENT);
	}

	private long registerDealer() {
		return AccountsTestClient.idOf(this.client.post("/api/accounts/register/dealer", """
				{"account": {"fullName": "Test Person", "email": "person@example.com", "password": "market2026day"},
				 "profile": {"businessName": "Test Agro", "registrationNumber": "TEST-REG-1", "districtId": 1}}
				"""));
	}

	private long registerBuyerWhoAsks() {
		long buyer = AccountsTestClient.idOf(this.client.post("/api/accounts/register/buyer", """
				{"account": {"fullName": "Test Buyer", "email": "buyer@example.com", "password": "market2026day"},
				 "profile": {"districtId": 1, "phone": "0771234567"}}
				"""));
		assertThat(this.client
			.send(HttpMethod.POST, "/api/accounts/buyer-profile/verification-request", null, buyer, "BUYER")
			.getResponse()
			.getStatus()).isLessThan(300);
		return buyer;
	}

	private long requestOf(long user) {
		return this.jdbc.queryForObject("select max(id) from verification_requests where user_id = ?", Long.class,
				user);
	}

	private int roles(long user) {
		return this.jdbc.queryForObject("select count(*) from user_roles where user_id = ?", Integer.class, user);
	}

	private MvcTestResult get(String path) {
		return send(HttpMethod.GET, path, null, "ADMIN");
	}

	private MvcTestResult decide(long request, String action, String body) {
		return send(HttpMethod.POST, PATH + "/" + request + "/" + action, body, "ADMIN");
	}

	private MvcTestResult send(HttpMethod method, String path, String body, String role) {
		return this.client.send(method, path, body, this.admin, role);
	}

}
