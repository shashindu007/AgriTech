package lk.agritech.connect.accounts;

import java.util.Arrays;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.accounts.events.VerificationDecided;
import lk.agritech.connect.shared.audit.AuditTestRows;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * Dealers and officers sign up, wait, and get the role only when an administrator
 * approves (ATC-008). Made-up people only.
 */
@IntegrationTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class ApplicationApiTests {

	private static final String APPLICATION = "/api/accounts/application";

	private static final String ACCOUNT = """
			{"fullName": "Test Person", "email": "%s@example.com", "password": "market2026day"}
			""";

	private static final String DEALER = """
			{"businessName": "Test Agro", "registrationNumber": "TEST-REG-1", "districtId": 1, "phone": "0112345678"}
			""";

	private static final String OFFICER = """
			{"officerNumber": "TEST-OFF-1", "districtId": 4, "serviceArea": "Test Division"}
			""";

	private AccountsTestClient client;

	private AccountsApi accounts;

	private JdbcTemplate jdbc;

	private long admin;

	@Autowired
	private ApplicationEvents events;

	@BeforeEach
	void setUp(@Autowired MockMvcTester mvc, @Autowired AccessTokenIssuer issuer, @Autowired JdbcTemplate jdbc,
			@Autowired AccountsApi accounts) {
		this.jdbc = jdbc;
		this.accounts = accounts;
		this.client = new AccountsTestClient(mvc, issuer, jdbc);
		this.client.deleteAll();
		this.admin = this.jdbc.queryForObject("""
				insert into users (full_name, email, password_hash, preferred_language)
				values ('Test Admin', 'admin@example.com', 'x', 'EN') returning id
				""", Long.class);
	}

	@AfterEach
	void removeTestData() {
		this.client.deleteAll();
	}

	@Test
	void aDealerStartsWithoutARoleAndWaits() {
		MvcTestResult registered = register("dealer", DEALER);

		assertThat(registered).hasStatus(HttpStatus.CREATED);
		assertThat(registered).bodyJson().extractingPath("$.roles").asArray().isEmpty();
		MvcTestResult application = get(AccountsTestClient.idOf(registered));
		assertThat(application).hasStatusOk();
		assertThat(application).bodyJson().extractingPath("$.role").isEqualTo("DEALER");
		assertThat(application).bodyJson().extractingPath("$.dealer.registrationNumber").isEqualTo("TEST-REG-1");
		assertThat(application).bodyJson().extractingPath("$.dealer.phone").isEqualTo("+94112345678");
		assertThat(application).bodyJson().extractingPath("$.verification.status").isEqualTo("PENDING");
	}

	@Test
	void anOfficerIsAskedForTheIdAndServiceArea() {
		long officer = AccountsTestClient.idOf(register("officer", OFFICER));

		MvcTestResult application = get(officer);
		assertThat(application).bodyJson().extractingPath("$.role").isEqualTo("OFFICER");
		assertThat(application).bodyJson().extractingPath("$.officer.officerNumber").isEqualTo("TEST-OFF-1");
		assertThat(application).bodyJson().extractingPath("$.officer.serviceArea").isEqualTo("Test Division");

		MvcTestResult withoutId = register("officer", OFFICER.replace("TEST-OFF-1", " "));
		assertThat(withoutId).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(withoutId).bodyJson().extractingPath("$.errors[0].field").isEqualTo("profile.officerNumber");
	}

	@ParameterizedTest
	@ValueSource(strings = { "businessName", "registrationNumber", "districtId" })
	void aDealerMustGiveTheBusinessDetails(String field) {
		MvcTestResult result = register("dealer", DEALER.replace("\"" + field + "\"", "\"other\""));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("profile." + field);
	}

	@Test
	void approvalGivesTheRoleAndTellsTheOtherModules() {
		long officer = AccountsTestClient.idOf(register("officer", OFFICER));
		assertThat(signedInRoles()).isEmpty();
		assertThat(this.client.send(HttpMethod.GET, "/api/guidance/articles", null, officer))
			.hasStatus(HttpStatus.FORBIDDEN);

		long request = openRequest().id();
		this.accounts.approveVerification(request, this.admin);

		assertThat(get(officer)).bodyJson().extractingPath("$.verification.status").isEqualTo("APPROVED");
		assertThat(signedInRoles()).containsExactly("OFFICER");
		assertThat(this.events.stream(VerificationDecided.class))
			.containsExactly(new VerificationDecided(request, officer, "OFFICER", true, null));
		assertThat(new AuditTestRows(this.jdbc).of("verification_requests", request)).singleElement()
			.satisfies((row) -> {
				assertThat(row.actorId()).isEqualTo(this.admin);
				assertThat(row.action()).isEqualTo("VERIFICATION_APPROVED");
				assertThat(row.before()).contains("PENDING");
				assertThat(row.after()).contains("APPROVED", "OFFICER");
			});
		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.accounts.rejectVerification(request, this.admin, "Too late"));
	}

	@Test
	void aRefusalNeedsAReasonAndGivesNoRole() {
		long dealer = AccountsTestClient.idOf(register("dealer", DEALER));
		long request = openRequest().id();

		assertThatExceptionOfType(InvalidInputException.class)
			.isThrownBy(() -> this.accounts.rejectVerification(request, this.admin, " "));
		this.accounts.rejectVerification(request, this.admin, " Number not found ");

		assertThat(get(dealer)).bodyJson().extractingPath("$.verification.status").isEqualTo("REJECTED");
		assertThat(get(dealer)).bodyJson().extractingPath("$.verification.reason").isEqualTo("Number not found");
		assertThat(signedInRoles()).isEmpty();
		assertThat(this.events.stream(VerificationDecided.class))
			.containsExactly(new VerificationDecided(request, dealer, "DEALER", false, "Number not found"));
		assertThat(new AuditTestRows(this.jdbc).of("verification_requests", request)).singleElement()
			.satisfies((row) -> {
				assertThat(row.action()).isEqualTo("VERIFICATION_REJECTED");
				assertThat(row.reason()).isEqualTo("Number not found");
			});
	}

	@Test
	void afterARefusalTheDealerCorrectsTheDetailsAndAsksAgain() {
		long dealer = AccountsTestClient.idOf(register("dealer", DEALER));
		this.accounts.rejectVerification(openRequest().id(), this.admin, "Number not found");

		MvcTestResult saved = save(dealer, "dealer", DEALER.replace("TEST-REG-1", "TEST-REG-2"));

		assertThat(saved).hasStatusOk();
		assertThat(saved).bodyJson().extractingPath("$.verification.status").isEqualTo("PENDING");
		assertThat(openRequest().registrationNumber()).isEqualTo("TEST-REG-2");
		assertThat(openRequest().fullName()).isEqualTo("New Name");
	}

	@Test
	void aNewNameOnTheApplicationTakesTheBuyerBadge() {
		long dealer = AccountsTestClient.idOf(register("dealer", DEALER));
		this.accounts.rejectVerification(openRequest().id(), this.admin, "Number not found");
		this.jdbc.update("""
				insert into verification_requests (user_id, role_id, status, decided_at)
				select ?, id, 'APPROVED', now() from roles where code = 'BUYER'
				""", dealer);

		save(dealer, "dealer", DEALER);

		assertThat(this.accounts.findVerified(List.of(dealer), "BUYER")).isEmpty();
	}

	@Test
	void anAdministratorCannotApproveDetailsThatChangedMeanwhile() {
		long dealer = AccountsTestClient.idOf(register("dealer", DEALER));
		long seen = openRequest().id();

		save(dealer, "dealer", DEALER.replace("TEST-REG-1", "TEST-REG-2"));

		assertThatExceptionOfType(NotFoundException.class)
			.isThrownBy(() -> this.accounts.approveVerification(seen, this.admin));
		assertThat(this.accounts.countOpenVerifications(List.of("DEALER"))).isOne();
	}

	@Test
	void approvedDetailsCannotBeChangedAnyMore() {
		long dealer = AccountsTestClient.idOf(register("dealer", DEALER));
		this.accounts.approveVerification(openRequest().id(), this.admin);

		assertThat(save(dealer, "dealer", DEALER)).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void documentsMustBeTheUsersOwnAndReachTheAdministrator() {
		long dealer = AccountsTestClient.idOf(register("dealer", DEALER));
		long own = insertFile(dealer, "VERIFICATION_DOCUMENT");
		long ofSomeoneElse = insertFile(this.admin, "VERIFICATION_DOCUMENT");
		long forAnotherPurpose = insertFile(dealer, "CROP_PHOTO");

		assertThat(save(dealer, "dealer", DEALER, own, ofSomeoneElse)).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(save(dealer, "dealer", DEALER, forAnotherPurpose)).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(save(dealer, "dealer", DEALER, 1, 2, 3, 4)).bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("fileIds");
		assertThat(save(dealer, "dealer", DEALER, own, own)).hasStatusOk();

		assertThat(openRequest().fileIds()).containsExactly(own);
		assertThat(this.client.send(HttpMethod.DELETE, "/api/shared/files/" + own, null, dealer))
			.hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void theApplicationIsOnlyForTheOwnerAndTheRightRole() {
		long dealer = AccountsTestClient.idOf(register("dealer", DEALER));

		assertThat(get(this.admin)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(save(dealer, "officer", OFFICER)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(save(dealer, "dealer", DEALER.replace("\"districtId\": 1", "\"districtId\": 99")))
			.hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void aRoleThatIsTakenAwayCanBeAskedForAgain() {
		long dealer = AccountsTestClient.idOf(register("dealer", DEALER));
		long request = openRequest().id();
		this.accounts.approveVerification(request, this.admin);

		assertThat(this.client.send(HttpMethod.PUT, "/api/admin/users/" + dealer + "/roles", """
				{"roles": ["BUYER"]}
				""", this.admin, "ADMIN")).hasStatusOk();

		assertThat(get(dealer)).bodyJson().extractingPath("$.verification.status").isEqualTo("REMOVED");
		assertThat(new AuditTestRows(this.jdbc).of("verification_requests", request))
			.extracting(AuditTestRows.Row::action)
			.containsExactly("VERIFICATION_APPROVED", "VERIFICATION_REMOVED");
		assertThat(save(dealer, "dealer", DEALER)).hasStatusOk();
	}

	@Test
	void theQueueShowsTheLongestWaitingFirstAndOnlyTheseRoles() {
		register("dealer", DEALER);
		this.client.post("/api/accounts/register/officer", """
				{"account": %s, "profile": %s}
				""".formatted(ACCOUNT.formatted("second"), OFFICER));

		List<String> both = List.of("DEALER", "OFFICER");
		assertThat(this.accounts.findOpenVerifications(both, 10, 0)).extracting(VerificationRequest::role)
			.containsExactly("DEALER", "OFFICER");
		assertThat(this.accounts.findOpenVerifications(both, 1, 1)).extracting(VerificationRequest::serviceArea)
			.containsExactly("Test Division");
		assertThat(this.accounts.countOpenVerifications(both)).isEqualTo(2);
		assertThat(this.accounts.countOpenVerifications(List.of("BUYER"))).isZero();
		assertThat(this.accounts.findOpenVerifications(List.of(), 10, 0)).isEmpty();
		assertThat(openRequest().toString()).doesNotContain("example.com").doesNotContain("Test Person");
	}

	private MvcTestResult register(String role, String profile) {
		return this.client.post("/api/accounts/register/" + role, """
				{"account": %s, "profile": %s}
				""".formatted(ACCOUNT.formatted("person"), profile));
	}

	/** A user without any role, as in the access token of someone who waits. */
	private MvcTestResult get(long user) {
		return this.client.send(HttpMethod.GET, APPLICATION, null, user);
	}

	private MvcTestResult save(long user, String role, String profile, long... fileIds) {
		return this.client.send(HttpMethod.PUT, APPLICATION + "/" + role, """
				{"fullName": "New Name", "profile": %s, "fileIds": %s}
				""".formatted(profile, Arrays.toString(fileIds)), user);
	}

	private VerificationRequest openRequest() {
		return this.accounts.findOpenVerifications(List.of("DEALER", "OFFICER"), 1, 0).getFirst();
	}

	/** The roles that the user gets with the next sign-in. */
	private List<String> signedInRoles() {
		MvcTestResult result = this.client.post("/api/accounts/sign-in", """
				{"email": "person@example.com", "password": "market2026day"}
				""");
		assertThat(result).hasStatusOk();
		return JsonPath.read(new String(result.getResponse().getContentAsByteArray()), "$.user.roles");
	}

	private long insertFile(long owner, String purpose) {
		return this.jdbc.queryForObject("""
				insert into files (owner_id, purpose, content_type, size_bytes, storage_key, scan_status)
				values (?, ?, 'image/jpeg', 1, gen_random_uuid() || '.jpg', 'CLEAN') returning id
				""", Long.class, owner, purpose);
	}

}
