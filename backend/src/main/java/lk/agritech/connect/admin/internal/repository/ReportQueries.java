package lk.agritech.connect.admin.internal.repository;

import java.sql.Types;
import java.util.Optional;

import lk.agritech.connect.admin.internal.domain.ReportReason;
import lk.agritech.connect.admin.internal.domain.ReportTarget;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Database work for the reports of users (ATC-062), with plain SQL. */
@Repository
public class ReportQueries {

	/**
	 * Returns no ID when the user already has an open report about it, also when two are
	 * sent at the same moment (unique index reports_one_open_uk).
	 */
	private static final String INSERT = """
			insert into reports (reporter_id, target_type, target_id, listing_id, reason, details)
			values (:reporterId, :targetType, :targetId, :listingId, :reason, :details)
			on conflict (reporter_id, target_type, target_id, listing_id)
			    where status in ('OPEN', 'IN_REVIEW') do nothing
			returning id
			""";

	private final JdbcClient jdbc;

	ReportQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @return the ID of the new report, or empty when the user already has an open one
	 * about the same thing
	 */
	public Optional<Long> insert(NewReport report) {
		return this.jdbc.sql(INSERT)
			.param("reporterId", report.reporterId())
			.param("targetType", report.targetType().name())
			.param("targetId", report.targetId())
			.param("listingId", report.listingId(), Types.BIGINT)
			.param("reason", report.reason().name())
			.param("details", report.details(), Types.VARCHAR)
			.query(Long.class)
			.optional();
	}

	/**
	 * A report to save. The details may be null, except for the reason OTHER.
	 *
	 * @param listingId the listing where a seller was reported; null for other reports
	 */
	public record NewReport(long reporterId, ReportTarget targetType, long targetId, Long listingId,
			ReportReason reason, String details) {

	}

}
