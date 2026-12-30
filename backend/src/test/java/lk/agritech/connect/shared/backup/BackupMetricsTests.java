package lk.agritech.connect.shared.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import lk.agritech.connect.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** The two numbers behind the "Database backup" alert (docs/runbook/monitoring.md). */
@IntegrationTest
@Transactional
class BackupMetricsTests {

	private final MeterRegistry registry = new SimpleMeterRegistry();

	@Autowired
	private JdbcClient jdbc;

	private BackupMetrics metrics;

	@BeforeEach
	void setUp() {
		this.jdbc.sql("delete from job_runs").update();
		this.metrics = new BackupMetrics(this.jdbc, this.registry);
	}

	@Test
	void staysQuietWhereNoBackupEverRan() {
		this.metrics.refresh();

		assertThat(age()).isNaN();
		assertThat(failed()).isZero();
	}

	@Test
	void countsTheAgeFromTheNewestGoodBackup() {
		save("SUCCEEDED", 50);
		save("SUCCEEDED", 26);
		this.metrics.refresh();

		assertThat(age()).isCloseTo(hours(26), within(60.0));
		assertThat(failed()).isZero();
	}

	@Test
	void aFailedBackupDoesNotCountAsGood() {
		save("SUCCEEDED", 26);
		save("FAILED", 2);
		this.metrics.refresh();

		assertThat(age()).isCloseTo(hours(26), within(60.0));
		assertThat(failed()).isOne();
	}

	@Test
	void aGoodBackupEndsTheProblem() {
		save("FAILED", 26);
		save("SUCCEEDED", 2);
		this.metrics.refresh();

		assertThat(age()).isCloseTo(hours(2), within(60.0));
		assertThat(failed()).isZero();
	}

	@Test
	void aRunningBackupKeepsTheLastResult() {
		save("FAILED", 3);
		save("RUNNING", 1);
		this.metrics.refresh();

		assertThat(failed()).isOne();
	}

	@Test
	void aFirstBackupThatNeverEndsIsNoticed() {
		save("RUNNING", 30);
		this.metrics.refresh();

		assertThat(age()).isCloseTo(hours(30), within(60.0));
	}

	@Test
	void otherJobsAreNotBackups() {
		this.jdbc.sql("insert into job_runs (job_name, status, finished_at) values ('OTHER_JOB', 'FAILED', now())")
			.update();
		this.metrics.refresh();

		assertThat(age()).isNaN();
		assertThat(failed()).isZero();
	}

	private void save(String status, int hoursAgo) {
		this.jdbc.sql("""
				insert into job_runs (job_name, status, started_at, finished_at)
				select 'DB_BACKUP', :status, at, case when :status <> 'RUNNING' then at end
				from (select now() - make_interval(hours => :hoursAgo) as at) as run
				""").param("status", status).param("hoursAgo", hoursAgo).update();
	}

	private double age() {
		return this.registry.get("agritech.backup.age").gauge().value();
	}

	private double failed() {
		return this.registry.get("agritech.backup.failed").gauge().value();
	}

	private static double hours(int hours) {
		return Duration.ofHours(hours).toSeconds();
	}

}
