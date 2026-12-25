package lk.agritech.connect.shared.audit;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import lk.agritech.connect.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatException;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/** The audit history can only grow, together with the change it is about (ATC-097). */
@IntegrationTest
class AuditLogTests {

	/** Each test has its own record, because rows cannot be removed. */
	private static final AtomicLong RECORD = new AtomicLong();

	@Autowired
	private AuditLog audit;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private final long id = RECORD.incrementAndGet();

	@Test
	void keepsWhoWhatWhyBeforeAndAfter() {
		transaction().executeWithoutResult((status) -> this.audit.record(entry(7L)));

		assertThat(rows().of("test_records", this.id))
			.containsExactly(new AuditTestRows.Row(7L, "TEST_CHANGED", "Because", "{\"value\": 1}", "{\"value\": 2}"));
		assertThat(this.jdbc
			.queryForObject("select created_at > now() - interval '1 minute' from audit_logs where entity_id = ? "
					+ "and entity = 'test_records'", Boolean.class, this.id))
			.isTrue();
	}

	@Test
	void theSystemCanBeTheActorAndValuesMayBeMissing() {
		transaction().executeWithoutResult((status) -> this.audit
			.record(new AuditEntry(null, "TEST_CHANGED", "test_records", this.id, null, null, null)));

		assertThat(rows().of("test_records", this.id))
			.containsExactly(new AuditTestRows.Row(null, "TEST_CHANGED", null, null, null));
	}

	@Test
	void belongsToTheTransactionOfTheChange() {
		assertThatExceptionOfType(IllegalTransactionStateException.class)
			.isThrownBy(() -> this.audit.record(entry(7L)));

		transaction().executeWithoutResult((status) -> {
			this.audit.record(entry(7L));
			status.setRollbackOnly();
		});
		assertThat(rows().of("test_records", this.id)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "update audit_logs set reason = 'Changed'", "delete from audit_logs",
			"truncate table audit_logs" })
	void theApplicationCannotChangeTheHistory(String sql) {
		assertThatException().isThrownBy(() -> this.jdbc.update(sql))
			.havingRootCause()
			.withMessageContaining("permission denied for table audit_logs");
	}

	private AuditEntry entry(Long actor) {
		return new AuditEntry(actor, "TEST_CHANGED", "test_records", this.id, "Because", Map.of("value", 1),
				Map.of("value", 2));
	}

	private AuditTestRows rows() {
		return new AuditTestRows(this.jdbc);
	}

	private TransactionTemplate transaction() {
		return new TransactionTemplate(this.transactionManager);
	}

}
