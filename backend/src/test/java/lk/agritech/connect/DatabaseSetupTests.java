package lk.agritech.connect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.sql.SQLException;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Checks the database setup: Flyway migrates as the migration user, the application runs
 * as the app user, and the app user can work with rows but cannot change the schema.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class DatabaseSetupTests {

	/** PostgreSQL error code "insufficient_privilege". */
	private static final String INSUFFICIENT_PRIVILEGE = "42501";

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void flywayAppliedAllMigrationsAsMigrationUser() {
		Integer failed = this.jdbc.queryForObject("select count(*) from flyway_schema_history where not success",
				Integer.class);
		String installedBy = this.jdbc.queryForObject(
				"select installed_by from flyway_schema_history where version is not null order by installed_rank limit 1",
				String.class);

		assertThat(failed).isZero();
		assertThat(installedBy).isEqualTo(TestcontainersConfiguration.MIGRATOR_USER);
	}

	@Test
	void applicationConnectsAsAppUser() {
		assertThat(this.jdbc.queryForObject("select current_user", String.class))
			.isEqualTo(TestcontainersConfiguration.APP_USER);
	}

	@Test
	void appUserCanReadAndWriteRows() {
		UUID id = UUID.randomUUID();

		int inserted = this.jdbc.update("""
				insert into event_publication (id, listener_id, event_type, serialized_event, publication_date)
				values (?, 'test-listener', 'test.Event', '{}', now())
				""", id);
		Integer found = this.jdbc.queryForObject("select count(*) from event_publication where id = ?", Integer.class,
				id);
		int deleted = this.jdbc.update("delete from event_publication where id = ?", id);

		assertThat(inserted).isOne();
		assertThat(found).isOne();
		assertThat(deleted).isOne();
	}

	@Test
	void appUserCannotChangeTheSchema() {
		assertThat(sqlStateOf(() -> this.jdbc.execute("create table not_allowed (id int)")))
			.isEqualTo(INSUFFICIENT_PRIVILEGE);
		assertThat(sqlStateOf(() -> this.jdbc.execute("drop table event_publication")))
			.isEqualTo(INSUFFICIENT_PRIVILEGE);
	}

	@Test
	void postgisIsAvailable() {
		Double metres = this.jdbc.queryForObject("""
				select ST_Distance(
				    ST_GeogFromText('POINT(79.8612 6.9271)'),
				    ST_GeogFromText('POINT(80.6337 7.2906)'))
				""", Double.class);

		// Colombo -> Kandy is roughly 94 km in a straight line
		assertThat(metres).isBetween(90_000.0, 100_000.0);
	}

	/** Runs SQL that must fail and returns PostgreSQL's error code. */
	private static String sqlStateOf(ThrowingCallable sql) {
		DataAccessException failure = catchThrowableOfType(DataAccessException.class, sql);
		assertThat(failure).as("SQL should have been rejected").isNotNull();
		assertThat(failure.getMostSpecificCause()).isInstanceOf(SQLException.class);
		return ((SQLException) failure.getMostSpecificCause()).getSQLState();
	}

}
