package lk.agritech.connect.admin.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.admin.internal.domain.ModerationAction;
import lk.agritech.connect.admin.internal.domain.ReportReason;
import lk.agritech.connect.admin.internal.domain.ReportTarget;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for handling reports (ATC-092), with plain SQL. All open reports about
 * the same listing or user are one case.
 */
@Repository
public class ModerationQueries {

	private static final String OPEN = "status in ('OPEN', 'IN_REVIEW')";

	private static final String SELECT_REPORT = """
			select id, reporter_id, target_type, target_id, listing_id, reason, details, created_at from reports
			""";

	/** The case that waits longest comes first. */
	private static final String CASES = """
			select target_type, target_id, min(created_at) as first_at, max(id) as newest_id, count(*) as reports
			from reports where
			""" + OPEN + """
			 group by target_type, target_id
			order by first_at, newest_id
			limit :limit offset :offset
			""";

	private static final String COUNT_CASES = "select count(*) from (select distinct target_type, target_id from reports where "
			+ OPEN + ")";

	private static final String REPORTS_OF_CASE = SELECT_REPORT
			+ "where target_type = :type and target_id = :targetId and " + OPEN + " order by id desc limit :limit";

	private static final String FIND_REPORT = SELECT_REPORT + "where id = :id";

	/** Always in the same order, so two administrators never wait for each other. */
	private static final String LOCK_OPEN = SELECT_REPORT
			+ "where target_type = :type and target_id = :targetId and id <= :newestId and " + OPEN
			+ " order by id for update";

	private static final String CLOSE = """
			update reports set status = :status, handled_by = :adminId, resolution = :reason, resolved_at = now(),
			                   action_id = :actionId
			where id in (:ids)
			""";

	private static final String INSERT_ACTION = """
			insert into moderation_actions (admin_id, action, target_type, target_id, reason)
			values (:adminId, :action, :type, :targetId, :reason)
			returning id
			""";

	private static final String LAST_TAKE_DOWN = """
			select id from moderation_actions
			where target_type = 'LISTING' and target_id = :listingId and action in ('HIDE', 'REMOVE')
			order by id desc limit 1
			""";

	private static final String ACTIONS = """
			select a.id, a.admin_id, a.action, a.target_type, a.target_id, a.reason, a.created_at,
			       (select count(*) from reports r where r.action_id = a.id) as reports
			from moderation_actions a
			order by a.id desc
			limit :limit offset :offset
			""";

	private static final String COUNT_ACTIONS = "select count(*) from moderation_actions";

	private static final String COUNT_WARNINGS = """
			select count(*) from moderation_actions
			where target_type = 'USER' and target_id = :userId and action = 'WARN'
			""";

	private static final String LAST_SUSPENSIONS = """
			select distinct on (target_id) target_id, reason, created_at from moderation_actions
			where target_type = 'USER' and action = 'SUSPEND_USER' and target_id in (:userIds)
			order by target_id, id desc
			""";

	private final JdbcClient jdbc;

	ModerationQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public List<CaseRow> findCases(int limit, long offset) {
		return this.jdbc.sql(CASES)
			.param("limit", limit)
			.param("offset", offset)
			.query((row, number) -> new CaseRow(ReportTarget.valueOf(row.getString("target_type")),
					row.getLong("target_id"), instant(row, "first_at"), row.getLong("reports")))
			.list();
	}

	public long countCases() {
		return this.jdbc.sql(COUNT_CASES).query(Long.class).single();
	}

	/** The open reports of a case, the newest first. */
	public List<ReportRow> findOpenReports(ReportTarget type, long targetId, int limit) {
		return this.jdbc.sql(REPORTS_OF_CASE)
			.param("type", type.name())
			.param("targetId", targetId)
			.param("limit", limit)
			.query(ModerationQueries::report)
			.list();
	}

	/** A report, open or handled. */
	public Optional<ReportRow> findReport(long reportId) {
		return this.jdbc.sql(FIND_REPORT).param("id", reportId).query(ModerationQueries::report).optional();
	}

	/**
	 * This report and the older ones of the same case that are still open. They cannot
	 * change until the end of the transaction.
	 */
	public List<ReportRow> lockOpenUpTo(ReportRow newest) {
		return this.jdbc.sql(LOCK_OPEN)
			.param("type", newest.targetType().name())
			.param("targetId", newest.targetId())
			.param("newestId", newest.id())
			.query(ModerationQueries::report)
			.list();
	}

	/** Lock the reports first. */
	public void close(Collection<Long> reportIds, boolean dismissed, long adminId, String reason, long actionId) {
		this.jdbc.sql(CLOSE)
			.param("ids", reportIds)
			.param("status", dismissed ? "DISMISSED" : "RESOLVED")
			.param("adminId", adminId)
			.param("reason", reason)
			.param("actionId", actionId, Types.BIGINT)
			.update();
	}

	/**
	 * @return the ID of the saved decision
	 */
	public long insertAction(long adminId, ModerationAction action, ReportTarget type, long targetId, String reason) {
		return this.jdbc.sql(INSERT_ACTION)
			.param("adminId", adminId)
			.param("action", action.name())
			.param("type", type.name())
			.param("targetId", targetId)
			.param("reason", reason)
			.query(Long.class)
			.single();
	}

	/** The decision that hid or removed this listing last. */
	public Optional<Long> findLastTakeDown(long listingId) {
		return this.jdbc.sql(LAST_TAKE_DOWN).param("listingId", listingId).query(Long.class).optional();
	}

	/** Every decision, the newest first. */
	public List<ActionRow> findActions(int limit, long offset) {
		return this.jdbc.sql(ACTIONS)
			.param("limit", limit)
			.param("offset", offset)
			.query((row, number) -> new ActionRow(row.getLong("id"), row.getLong("admin_id"),
					ModerationAction.valueOf(row.getString("action")),
					ReportTarget.valueOf(row.getString("target_type")), row.getLong("target_id"),
					row.getString("reason"), instant(row, "created_at"), row.getLong("reports")))
			.list();
	}

	public long countActions() {
		return this.jdbc.sql(COUNT_ACTIONS).query(Long.class).single();
	}

	public long countWarnings(long userId) {
		return this.jdbc.sql(COUNT_WARNINGS).param("userId", userId).query(Long.class).single();
	}

	/** When and why each user was suspended last; the caller gives at least one ID. */
	public Map<Long, SuspensionRow> findLastSuspensions(Collection<Long> userIds) {
		Map<Long, SuspensionRow> found = new HashMap<>();
		this.jdbc.sql(LAST_SUSPENSIONS).param("userIds", userIds).query((row) -> {
			found.put(row.getLong("target_id"), new SuspensionRow(row.getString("reason"), instant(row, "created_at")));
		});
		return found;
	}

	private static ReportRow report(ResultSet row, int number) throws SQLException {
		return new ReportRow(row.getLong("id"), row.getLong("reporter_id"),
				ReportTarget.valueOf(row.getString("target_type")), row.getLong("target_id"),
				row.getObject("listing_id", Long.class), ReportReason.valueOf(row.getString("reason")),
				row.getString("details"), instant(row, "created_at"));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		return row.getObject(column, OffsetDateTime.class).toInstant();
	}

	/** Everything open about one listing or user. */
	public record CaseRow(ReportTarget targetType, long targetId, Instant firstReportedAt, long reportCount) {

	}

	/**
	 * One report.
	 *
	 * @param listingId the listing where a seller was reported; null for a listing
	 */
	public record ReportRow(long id, long reporterId, ReportTarget targetType, long targetId, Long listingId,
			ReportReason reason, String details, Instant createdAt) {

		/** The listing this is about, or where its seller was reported; may be null. */
		public Long aboutListing() {
			return (this.targetType == ReportTarget.LISTING) ? Long.valueOf(this.targetId) : this.listingId;
		}

	}

	/** A decision, with how many reports it closed. */
	public record ActionRow(long id, long adminId, ModerationAction action, ReportTarget targetType, long targetId,
			String reason, Instant createdAt, long reportCount) {

	}

	/** Why and when an account was suspended. */
	public record SuspensionRow(String reason, Instant suspendedAt) {

	}

}
