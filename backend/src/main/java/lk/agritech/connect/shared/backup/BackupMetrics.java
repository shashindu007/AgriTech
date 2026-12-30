package lk.agritech.connect.shared.backup;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.concurrent.TimeUnit;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.TimeGauge;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tells Prometheus how the nightly database backup is doing (ATC-106). The backup script
 * writes its runs into {@code job_runs}; the alert is in
 * {@code docs/runbook/monitoring.md}.
 * <p>
 * The table is read every few minutes and not at each question of Prometheus: with a
 * broken database, all other numbers must still arrive.
 */
@Component
class BackupMetrics {

	private final JdbcClient jdbc;

	private volatile Runs runs = new Runs(null, false);

	BackupMetrics(JdbcClient jdbc, MeterRegistry registry) {
		this.jdbc = jdbc;
		TimeGauge.builder("agritech.backup.age", this, TimeUnit.SECONDS, BackupMetrics::ageInSeconds)
			.description("Age of the newest good database backup")
			.register(registry);
		Gauge.builder("agritech.backup.failed", this, (metrics) -> metrics.runs.lastFailed() ? 1 : 0)
			.description("1 when the last finished database backup failed")
			.register(registry);
	}

	/**
	 * Without any good backup, the age counts from the first try. So a first backup that
	 * never ends is noticed too.
	 */
	@Scheduled(fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
	void refresh() {
		this.runs = this.jdbc.sql("""
				select coalesce(max(finished_at) filter (where status = 'SUCCEEDED'), min(started_at)) as good_since,
				       coalesce((array_agg(status order by started_at desc)
				           filter (where status <> 'RUNNING'))[1] = 'FAILED', false) as last_failed
				from job_runs
				where job_name = 'DB_BACKUP'
				""")
			.query((row, number) -> new Runs(row.getObject("good_since", OffsetDateTime.class),
					row.getBoolean("last_failed")))
			.single();
	}

	/** Not a number where no backup ever ran, such as a laptop: then no alert fires. */
	private double ageInSeconds() {
		OffsetDateTime goodSince = this.runs.goodSince();
		return (goodSince != null) ? Duration.between(goodSince.toInstant(), Instant.now()).toSeconds() : Double.NaN;
	}

	private record Runs(OffsetDateTime goodSince, boolean lastFailed) {
	}

}
