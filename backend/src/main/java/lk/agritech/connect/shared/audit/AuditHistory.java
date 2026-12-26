package lk.agritech.connect.shared.audit;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the audit history (ATC-097): the searchable page for administrators, and the
 * history of one record that its owner may see (ATC-015). <strong>It does not check who
 * is asking</strong>: the caller decides who may see which rows.
 */
@Service
public class AuditHistory {

	/** The days of a search are days in Sri Lanka, as the user sees them. */
	static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	/**
	 * Fixed SQL with one optional condition per filter: a filter that is null matches
	 * everything. The values are always parameters.
	 */
	private static final String MATCHES = """
			from audit_logs
			where (cast(:action as varchar) is null or action = :action)
			  and (cast(:entity as varchar) is null or entity = :entity)
			  and (cast(:entityId as bigint) is null or entity_id = :entityId)
			  and (cast(:actorId as bigint) is null or actor_id = :actorId)
			  and (cast(:from as timestamptz) is null or created_at >= :from)
			  and (cast(:before as timestamptz) is null or created_at < :before)
			""";

	private static final String COLUMNS = """
			select id, actor_id, action, entity, entity_id, reason, before_data::text as before_data,
			       after_data::text as after_data, created_at
			""";

	private static final String SEARCH = COLUMNS + MATCHES + " order by id desc limit :limit offset :offset";

	private static final String COUNT = "select count(*) " + MATCHES;

	private static final String OF_RECORD = COLUMNS + """
			from audit_logs where entity = :entity and entity_id = :entityId order by id
			""";

	private static final String ACTIONS = "select distinct action from audit_logs order by action";

	private static final String ENTITIES = "select distinct entity from audit_logs order by entity";

	private static final TypeReference<Map<String, Object>> VALUES = new TypeReference<>() {
	};

	private final JdbcClient jdbc;

	private final JsonMapper json;

	AuditHistory(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	/**
	 * One page of the rows that match, the newest first.
	 * @param limit rows per page, at least 1
	 * @param offset rows to skip
	 */
	@Transactional(readOnly = true)
	public List<AuditRecord> search(AuditSearch search, int limit, long offset) {
		return withFilters(this.jdbc.sql(SEARCH), search).param("limit", limit)
			.param("offset", offset)
			.query(this::toRecord)
			.list();
	}

	/** How many rows match, for the pages of {@link #search}. */
	@Transactional(readOnly = true)
	public long count(AuditSearch search) {
		Long count = withFilters(this.jdbc.sql(COUNT), search).query(Long.class).single();
		return (count != null) ? count : 0;
	}

	/** Every change of one record, the oldest first. */
	@Transactional(readOnly = true)
	public List<AuditRecord> of(String entity, long entityId) {
		return this.jdbc.sql(OF_RECORD)
			.param("entity", entity)
			.param("entityId", entityId)
			.query(this::toRecord)
			.list();
	}

	/** The actions that happened at least once, for the filter of the search page. */
	@Transactional(readOnly = true)
	public List<String> actions() {
		return this.jdbc.sql(ACTIONS).query(String.class).list();
	}

	/** The tables that have rows in the history, for the filter of the search page. */
	@Transactional(readOnly = true)
	public List<String> entities() {
		return this.jdbc.sql(ENTITIES).query(String.class).list();
	}

	private static JdbcClient.StatementSpec withFilters(JdbcClient.StatementSpec statement, AuditSearch search) {
		return statement.param("action", search.action(), Types.VARCHAR)
			.param("entity", search.entity(), Types.VARCHAR)
			.param("entityId", search.entityId(), Types.BIGINT)
			.param("actorId", search.actorId(), Types.BIGINT)
			.param("from", startOf(search.from()), Types.TIMESTAMP_WITH_TIMEZONE)
			.param("before", startOf((search.to() != null) ? search.to().plusDays(1) : null),
					Types.TIMESTAMP_WITH_TIMEZONE);
	}

	private static OffsetDateTime startOf(LocalDate day) {
		return (day != null) ? day.atStartOfDay(SRI_LANKA).toOffsetDateTime() : null;
	}

	private AuditRecord toRecord(ResultSet row, int number) throws SQLException {
		return new AuditRecord(row.getLong("id"), row.getObject("actor_id", Long.class), row.getString("action"),
				row.getString("entity"), row.getLong("entity_id"), row.getString("reason"),
				values(row.getString("before_data")), values(row.getString("after_data")),
				row.getTimestamp("created_at").toInstant());
	}

	/** A row saved with a list or a single value shows it under the key "value". */
	private Map<String, Object> values(String text) {
		if (text == null) {
			return null;
		}
		return text.strip().startsWith("{") ? this.json.readValue(text, VALUES)
				: Map.of("value", this.json.readValue(text, Object.class));
	}

}
