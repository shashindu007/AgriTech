package lk.agritech.connect.shared.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.sql.SQLException;
import java.util.Map;

import lk.agritech.connect.IntegrationTest;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * The {@code job_runs} table as {@code infra/scripts/backup.sh} uses it: the app user
 * records a run, then finishes it, and the database rejects inconsistent rows.
 */
@IntegrationTest
@Transactional
class JobRunsTableTests {

	/** PostgreSQL error code "check_violation". */
	private static final String CHECK_VIOLATION = "23514";

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void appUserRecordsAndFinishesARun() {
		Long id = this.jdbc.queryForObject(
				"insert into job_runs (job_name, details) values ('DB_BACKUP', '{\"env\": \"staging\"}') returning id",
				Long.class);

		int updated = this.jdbc.update("""
				update job_runs
				set status = 'SUCCEEDED', finished_at = now(), details = details || '{"bytes": 1234}'::jsonb
				where id = ?
				""", id);
		Map<String, Object> row = this.jdbc.queryForMap(
				"select status, started_at, finished_at, details ->> 'env' as env, details ->> 'bytes' as bytes from job_runs where id = ?",
				id);

		assertThat(updated).isOne();
		assertThat(row).containsEntry("status", "SUCCEEDED")
			.containsEntry("env", "staging")
			.containsEntry("bytes", "1234");
		assertThat(row.get("started_at")).isNotNull();
		assertThat(row.get("finished_at")).isNotNull();
	}

	@Test
	void newRunStartsAsRunning() {
		String status = this.jdbc
			.queryForObject("insert into job_runs (job_name) values ('DB_BACKUP') returning status", String.class);

		assertThat(status).isEqualTo("RUNNING");
	}

	@Test
	void unknownStatusIsRejected() {
		assertThat(sqlStateOf(() -> this.jdbc
			.update("insert into job_runs (job_name, status, finished_at) values ('DB_BACKUP', 'DONE', now())")))
			.isEqualTo(CHECK_VIOLATION);
	}

	@Test
	void finishedRunNeedsAnEndTime() {
		assertThat(sqlStateOf(
				() -> this.jdbc.update("insert into job_runs (job_name, status) values ('DB_BACKUP', 'FAILED')")))
			.isEqualTo(CHECK_VIOLATION);
	}

	@Test
	void runningRunHasNoEndTime() {
		assertThat(sqlStateOf(() -> this.jdbc
			.update("insert into job_runs (job_name, status, finished_at) values ('DB_BACKUP', 'RUNNING', now())")))
			.isEqualTo(CHECK_VIOLATION);
	}

	/** Runs SQL that must fail and returns PostgreSQL's error code. */
	private static String sqlStateOf(ThrowingCallable sql) {
		DataAccessException failure = catchThrowableOfType(DataAccessException.class, sql);
		assertThat(failure).as("SQL should have been rejected").isNotNull();
		assertThat(failure.getMostSpecificCause()).isInstanceOf(SQLException.class);
		return ((SQLException) failure.getMostSpecificCause()).getSQLState();
	}

}
