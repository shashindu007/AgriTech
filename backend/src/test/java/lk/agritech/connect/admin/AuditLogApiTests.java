package lk.agritech.connect.admin;

import java.util.Map;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The searchable audit history for administrators (ATC-097). Rows cannot be removed, so
 * every test writes rows of its own table name and searches only that one.
 */
@IntegrationTest
@AutoConfigureMockMvc
class AuditLogApiTests {

	private static final String PATH = "/api/admin/audit-logs";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private AuditLog audit;

	@Autowired
	private PlatformTransactionManager transactions;

	private final String entity = "test_audit_" + System.nanoTime();

	private long actorId;

	@BeforeEach
	void addAnActor() {
		this.actorId = this.jdbc.queryForObject("""
				insert into users (full_name, email, password_hash)
				values ('Test Admin', ?, 'not-a-real-hash') returning id
				""", Long.class, this.entity + "@example.com");
	}

	@AfterEach
	void removeTheActor() {
		this.jdbc.update("delete from users where id = ?", this.actorId);
	}

	@Test
	void findsTheChangesOfOneRecordTheNewestFirstWithTheActorsName() {
		record(this.actorId, "TEST_CHANGED", 1, "Wrong value", Map.of("value", 1), Map.of("value", 2));
		record(null, "TEST_ENDED", 1, null, Map.of("value", 2), null);
		record(this.actorId, "TEST_CHANGED", 2, null, null, null);

		MvcTestResult found = search("entity=" + this.entity + "&entityId=1");

		assertThat(found).hasStatusOk();
		assertThat(found).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
		assertThat(found).bodyJson()
			.extractingPath("$.items[*].action")
			.asArray()
			.containsExactly("TEST_ENDED", "TEST_CHANGED");
		assertThat(found).bodyJson().extractingPath("$.items[0].actorName").isNull();
		assertThat(found).bodyJson().extractingPath("$.items[1].actorName").isEqualTo("Test Admin");
		assertThat(found).bodyJson().extractingPath("$.items[1].reason").isEqualTo("Wrong value");
		assertThat(found).bodyJson().extractingPath("$.items[1].before.value").isEqualTo(1);
		assertThat(found).bodyJson().extractingPath("$.items[1].after.value").isEqualTo(2);
	}

	@Test
	void filtersByActionAndPersonAndDays() {
		record(this.actorId, "TEST_CHANGED", 1, null, null, null);
		record(null, "TEST_ENDED", 1, null, null, null);

		assertThat(search("entity=" + this.entity + "&action=TEST_ENDED")).bodyJson()
			.extractingPath("$.totalItems")
			.isEqualTo(1);
		assertThat(search("entity=" + this.entity + "&actorId=" + this.actorId)).bodyJson()
			.extractingPath("$.items[0].action")
			.isEqualTo("TEST_CHANGED");
		assertThat(search("entity=" + this.entity + "&from=2020-01-01&to=2020-12-31")).bodyJson()
			.extractingPath("$.totalItems")
			.isEqualTo(0);
		assertThat(search("entity=" + this.entity + "&from=2020-01-01")).bodyJson()
			.extractingPath("$.totalItems")
			.isEqualTo(2);
	}

	@Test
	void manyChangesComeInPagesOfTwenty() {
		for (int i = 0; i < 21; i++) {
			record(null, "TEST_CHANGED", i, null, null, null);
		}

		MvcTestResult second = search("entity=" + this.entity + "&page=1");

		assertThat(second).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
		assertThat(second).bodyJson().extractingPath("$.items").asArray().hasSize(1);
		assertThat(second).bodyJson().extractingPath("$.items[0].entityId").isEqualTo(0);
	}

	@Test
	void theFilterOptionsHaveOnlyWhatHappened() {
		record(null, "TEST_OPTION_SEEN", 1, null, null, null);

		MvcTestResult options = this.mvc.get()
			.uri(PATH + "/filter-options")
			.header(HttpHeaders.AUTHORIZATION, bearer("ADMIN"))
			.exchange();

		assertThat(options).bodyJson().extractingPath("$.actions").asArray().contains("TEST_OPTION_SEEN");
		assertThat(options).bodyJson().extractingPath("$.entities").asArray().contains(this.entity);
	}

	@Test
	void aLastDayBeforeTheFirstIsRefused() {
		MvcTestResult result = search("from=2026-12-20&to=2026-12-01");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("to");
	}

	@Test
	void onlyAdministratorsMayRead() {
		for (String role : new String[] { "FARMER", "BUYER", "DEALER", "OFFICER" }) {
			assertThat(this.mvc.get().uri(PATH).header(HttpHeaders.AUTHORIZATION, bearer(role)).exchange())
				.hasStatus(HttpStatus.FORBIDDEN);
		}
		assertThat(this.mvc.get().uri(PATH).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private void record(Long actor, String action, long entityId, String reason, Object before, Object after) {
		new TransactionTemplate(this.transactions).executeWithoutResult((status) -> this.audit
			.record(new AuditEntry(actor, action, this.entity, entityId, reason, before, after)));
	}

	private MvcTestResult search(String query) {
		return this.mvc.get().uri(PATH + "?" + query).header(HttpHeaders.AUTHORIZATION, bearer("ADMIN")).exchange();
	}

	private String bearer(String role) {
		return "Bearer " + this.issuer.issue(this.actorId, Set.of(role)).value();
	}

}
