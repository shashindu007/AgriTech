package lk.agritech.connect.shared.audit;

import java.sql.Types;

import tools.jackson.databind.json.JsonMapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The audit history for every module (ATC-097): who changed what, when, why, before and
 * after. The database lets the application only add and read rows. See
 * {@code docs/audit.md}.
 */
@Service
public class AuditLog {

	private static final String INSERT = """
			insert into audit_logs (actor_id, action, entity, entity_id, reason, before_data, after_data)
			values (:actorId, :action, :entity, :entityId, :reason, cast(:before as jsonb), cast(:after as jsonb))
			""";

	private final JdbcClient jdbc;

	private final JsonMapper json;

	AuditLog(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	/**
	 * Adds one row. It must be called inside the transaction that saves the change, or it
	 * throws an exception: then there is never a change without its audit row, and never
	 * an audit row of a change that was undone.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(AuditEntry entry) {
		this.jdbc.sql(INSERT)
			.param("actorId", entry.actorId(), Types.BIGINT)
			.param("action", entry.action())
			.param("entity", entry.entity())
			.param("entityId", entry.entityId())
			.param("reason", entry.reason(), Types.VARCHAR)
			.param("before", toJson(entry.before()), Types.VARCHAR)
			.param("after", toJson(entry.after()), Types.VARCHAR)
			.update();
	}

	private String toJson(Object values) {
		return (values != null) ? this.json.writeValueAsString(values) : null;
	}

}
