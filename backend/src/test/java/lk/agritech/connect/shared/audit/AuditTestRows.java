package lk.agritech.connect.shared.audit;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Reads the audit history in tests. Tests cannot clean it up, because the application may
 * not delete from it, so always look at the rows of one record.
 */
public record AuditTestRows(JdbcTemplate jdbc) {

	/** The history of one record, the oldest first. */
	public List<Row> of(String entity, long entityId) {
		return this.jdbc.query("""
				select actor_id, action, reason, before_data::text, after_data::text from audit_logs
				where entity = ? and entity_id = ? order by id
				""",
				(row, number) -> new Row(row.getObject("actor_id", Long.class), row.getString("action"),
						row.getString("reason"), row.getString("before_data"), row.getString("after_data")),
				entity, entityId);
	}

	/**
	 * One row; the values are JSON with a space after each colon, or null.
	 */
	public record Row(Long actorId, String action, String reason, String before, String after) {

	}

}
