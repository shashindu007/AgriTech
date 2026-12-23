package lk.agritech.connect.weather.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import lk.agritech.connect.weather.internal.domain.WarningContent;
import lk.agritech.connect.weather.internal.domain.WarningRules;
import lk.agritech.connect.weather.internal.domain.WarningSeverity;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Saves and reads official warnings (ATC-035) with plain SQL. The SQL text is fixed and
 * every value is a named parameter.
 */
@Repository
public class WarningQueries {

	private static final String SELECT = """
			select w.id, w.source, w.severity, w.title_en, w.title_si, w.message_en, w.message_si, w.source_url,
			       w.issued_at, w.valid_until, w.version, w.created_at, w.updated_at,
			       array(select wd.district_id::int
			             from weather_warning_districts wd
			             where wd.warning_id = w.id
			             order by wd.district_id) as district_ids
			from weather_warnings w
			""";

	/**
	 * The same moments as {@link WarningRules#isActive}. Most severe first, then newest.
	 */
	private static final String SELECT_ACTIVE = SELECT + """
			where w.issued_at <= :now
			  and w.valid_until > :now
			  and exists (select 1
			              from weather_warning_districts covered
			              where covered.warning_id = w.id and covered.district_id = :districtId)
			order by case w.severity when 'WARNING' then 1 when 'WATCH' then 2 else 3 end, w.issued_at desc, w.id desc
			""";

	private static final String SELECT_PAGE = SELECT + """
			order by w.issued_at desc, w.id desc
			limit :size offset :offset
			""";

	private static final String INSERT = """
			insert into weather_warnings (source, severity, title_en, title_si, message_en, message_si, source_url,
			    issued_at, valid_until, created_at, updated_at)
			values (:source, :severity, :titleEn, :titleSi, :messageEn, :messageSi, :sourceUrl, :issuedAt,
			    :validUntil, :now, :now)
			returning id
			""";

	private static final String UPDATE = """
			update weather_warnings
			set severity = :severity,
			    title_en = :titleEn,
			    title_si = :titleSi,
			    message_en = :messageEn,
			    message_si = :messageSi,
			    source_url = :sourceUrl,
			    issued_at = :issuedAt,
			    valid_until = :validUntil,
			    version = version + 1,
			    updated_at = :now
			where id = :id
			""";

	private final JdbcClient jdbc;

	WarningQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The warnings that cover this district now. */
	public List<WarningRow> findActive(int districtId, Instant now) {
		return this.jdbc.sql(SELECT_ACTIVE)
			.param("districtId", districtId)
			.param("now", utc(now))
			.query((row, number) -> toRow(row))
			.list();
	}

	/** One page of all warnings, newest issue time first. */
	public List<WarningRow> findPage(int size, long offset) {
		return this.jdbc.sql(SELECT_PAGE)
			.param("size", size)
			.param("offset", offset)
			.query((row, number) -> toRow(row))
			.list();
	}

	public long count() {
		return this.jdbc.sql("select count(*) from weather_warnings").query(Long.class).single();
	}

	/**
	 * One warning, locked until the transaction ends, so two administrators never change
	 * it at the same time.
	 */
	public Optional<WarningRow> findForUpdate(long id) {
		return this.jdbc.sql(SELECT + "where w.id = :id for update of w")
			.param("id", id)
			.query((row, number) -> toRow(row))
			.optional();
	}

	public long insert(WarningContent content, Instant now) {
		long id = withContent(this.jdbc.sql(INSERT), content, now).param("source", WarningRules.SOURCE)
			.query(Long.class)
			.single();
		addDistricts(id, content.districtIds());
		return id;
	}

	public void update(long id, WarningContent content, Instant now) {
		withContent(this.jdbc.sql(UPDATE), content, now).param("id", id).update();
		this.jdbc.sql("delete from weather_warning_districts where warning_id = :id").param("id", id).update();
		addDistricts(id, content.districtIds());
	}

	/** Ends a warning at this moment. */
	public void end(long id, Instant now) {
		this.jdbc.sql("""
				update weather_warnings
				set valid_until = :now, version = version + 1, updated_at = :now
				where id = :id
				""").param("id", id).param("now", utc(now)).update();
	}

	private void addDistricts(long id, Collection<Integer> districtIds) {
		for (Integer districtId : districtIds) {
			this.jdbc.sql("insert into weather_warning_districts (warning_id, district_id) values (:id, :districtId)")
				.param("id", id)
				.param("districtId", districtId)
				.update();
		}
	}

	private static JdbcClient.StatementSpec withContent(JdbcClient.StatementSpec statement, WarningContent content,
			Instant now) {
		return statement.param("severity", content.severity().name())
			.param("titleEn", content.titleEn())
			.param("titleSi", content.titleSi())
			.param("messageEn", content.messageEn())
			.param("messageSi", content.messageSi())
			.param("sourceUrl", content.sourceUrl())
			.param("issuedAt", utc(content.issuedAt()))
			.param("validUntil", utc(content.validUntil()))
			.param("now", utc(now));
	}

	private static WarningRow toRow(ResultSet row) throws SQLException {
		List<Integer> districtIds = Stream.of((Integer[]) row.getArray("district_ids").getArray()).toList();
		WarningContent content = new WarningContent(WarningSeverity.valueOf(row.getString("severity")),
				row.getString("title_en"), row.getString("title_si"), row.getString("message_en"),
				row.getString("message_si"), row.getString("source_url"), instant(row, "issued_at"),
				instant(row, "valid_until"), districtIds);
		return new WarningRow(row.getLong("id"), row.getString("source"), content, row.getInt("version"),
				instant(row, "created_at"), instant(row, "updated_at"));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		return row.getObject(column, OffsetDateTime.class).toInstant();
	}

	private static OffsetDateTime utc(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}

}
