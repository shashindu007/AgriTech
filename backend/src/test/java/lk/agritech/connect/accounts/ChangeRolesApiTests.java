package lk.agritech.connect.accounts;

import java.util.List;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.audit.AuditTestRows;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** Only an administrator changes the roles of a user (ATC-009). Made-up people only. */
@IntegrationTest
@AutoConfigureMockMvc
class ChangeRolesApiTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private AccessTokenIssuer tokens;

	private long admin;

	private long farmer;

	@BeforeEach
	void createUsers() {
		cleanUp();
		this.admin = createUser("admin@example.com", 5);
		this.farmer = createUser("farmer@example.com", 1);
	}

	@AfterEach
	void cleanUp() {
		this.jdbc.update("delete from sessions");
		this.jdbc.update("delete from farmer_profiles");
		this.jdbc.update("delete from user_roles");
		this.jdbc.update("delete from users");
	}

	@Test
	void anAdministratorReplacesTheRolesAndTheUserSignsInAgain() {
		this.jdbc.update("""
				insert into sessions (user_id, family_id, token_hash, created_at, expires_at, family_expires_at)
				values (?, gen_random_uuid(), 'hash', now(), now() + interval '1 day', now() + interval '1 day')
				""", this.farmer);

		MvcTestResult result = change("ADMIN", this.farmer, "\"BUYER\", \"OFFICER\"");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.roles").asArray().containsExactly("BUYER", "OFFICER");
		assertThat(rolesOf(this.farmer)).containsExactly("BUYER", "OFFICER");
		assertThat(this.jdbc.queryForList("select distinct granted_by from user_roles where user_id = ?", Long.class,
				this.farmer))
			.containsExactly(this.admin);
		assertThat(this.jdbc.queryForObject("select ended_at is not null from sessions", Boolean.class)).isTrue();
		assertThat(new AuditTestRows(this.jdbc).of("users", this.farmer))
			.containsExactly(new AuditTestRows.Row(this.admin, "USER_ROLES_CHANGED", null, "{\"roles\": [\"FARMER\"]}",
					"{\"roles\": [\"BUYER\", \"OFFICER\"]}"));
	}

	@Test
	void theSameRolesChangeNothing() {
		this.jdbc.update("""
				insert into sessions (user_id, family_id, token_hash, created_at, expires_at, family_expires_at)
				values (?, gen_random_uuid(), 'hash', now(), now() + interval '1 day', now() + interval '1 day')
				""", this.farmer);

		assertThat(change("ADMIN", this.farmer, "\"FARMER\"")).hasStatusOk();

		assertThat(this.jdbc.queryForObject("select ended_at is null from sessions", Boolean.class)).isTrue();
		assertThat(new AuditTestRows(this.jdbc).of("users", this.farmer)).isEmpty();
	}

	@Test
	void everyOtherRoleIsRefused() {
		for (String role : List.of("FARMER", "BUYER", "DEALER", "OFFICER")) {
			assertThat(change(role, this.farmer, "\"ADMIN\"")).hasStatus(HttpStatus.FORBIDDEN);
		}
		assertThat(rolesOf(this.farmer)).containsExactly("FARMER");
	}

	@Test
	void theLastAdministratorStaysOne() {
		MvcTestResult result = change("ADMIN", this.admin, "\"FARMER\"");

		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(rolesOf(this.admin)).containsExactly("ADMIN");

		// A suspended administrator cannot sign in, so does not count
		long second = createUser("second.admin@example.com", 5);
		this.jdbc.update("update users set status = 'SUSPENDED' where id = ?", second);
		assertThat(change("ADMIN", this.admin, "\"FARMER\"")).hasStatus(HttpStatus.CONFLICT);
		this.jdbc.update("update users set status = 'ACTIVE' where id = ?", second);
		assertThat(change("ADMIN", this.admin, "\"FARMER\"")).hasStatusOk();
	}

	@Test
	void anUnknownUserIs404AndAnEmptyOrUnknownRoleIs400() {
		assertThat(change("ADMIN", 999_999_999, "\"FARMER\"")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(change("ADMIN", this.farmer, "")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(change("ADMIN", this.farmer, "\"KING\"")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(change("ADMIN", this.farmer, "null")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	private long createUser(String email, int roleId) {
		Long id = this.jdbc.queryForObject("""
				insert into users (full_name, email, password_hash) values ('Test Person', ?, 'hash') returning id
				""", Long.class, email);
		this.jdbc.update("insert into user_roles (user_id, role_id) values (?, ?)", id, roleId);
		return id;
	}

	private List<String> rolesOf(long userId) {
		return this.jdbc.queryForList("""
				select r.code from user_roles ur join roles r on r.id = ur.role_id where ur.user_id = ? order by r.id
				""", String.class, userId);
	}

	private MvcTestResult change(String callerRole, long userId, String roles) {
		return this.mvc.put()
			.uri("/api/admin/users/{id}/roles", userId)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.tokens.issue(this.admin, Set.of(callerRole)).value())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"roles\": [" + roles + "]}")
			.exchange();
	}

}
