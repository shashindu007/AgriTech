package lk.agritech.connect.guidance.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import lk.agritech.connect.guidance.internal.domain.AnnouncementContent;
import lk.agritech.connect.guidance.internal.domain.AudienceRole;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Saves and reads announcements (ATC-095) with plain SQL. The SQL text is fixed and every
 * value is a named parameter.
 */
@Repository
public class AnnouncementQueries {

	/** More than anyone reads; it only stops a page from growing without end. */
	private static final int SHOWN_MAX = 50;

	private static final String SELECT = """
			select a.id, a.title_en, a.title_si, a.text_en, a.text_si, a.audience_role, a.starts_on, a.ends_on,
			       a.ended_at, a.version, a.created_at, a.updated_at,
			       array(select d.district_id::int
			             from announcement_districts d
			             where d.announcement_id = a.id
			             order by d.district_id) as district_ids
			from announcements a
			""";

	/**
	 * The same days as {@code AnnouncementRules.state}. Role and district must both
	 * match; an empty role, or no districts, matches everyone.
	 */
	private static final String SELECT_SHOWN = SELECT + """
			where a.ended_at is null
			  and a.starts_on <= :today
			  and a.ends_on >= :today
			  and (a.audience_role is null or a.audience_role in (:roles))
			  and (not exists (select 1 from announcement_districts any_d where any_d.announcement_id = a.id)
			       or exists (select 1
			                  from announcement_districts mine
			                  where mine.announcement_id = a.id and mine.district_id in (:districtIds)))
			order by a.starts_on desc, a.id desc
			limit :max
			""";

	private static final String SELECT_PAGE = SELECT + """
			order by a.starts_on desc, a.id desc
			limit :size offset :offset
			""";

	private static final String INSERT = """
			insert into announcements (author_id, title_en, title_si, text_en, text_si, audience_role, starts_on,
			    ends_on, created_at, updated_at)
			values (:authorId, :titleEn, :titleSi, :textEn, :textSi, :role, :startsOn, :endsOn, :now, :now)
			returning id
			""";

	private static final String UPDATE = """
			update announcements
			set title_en = :titleEn,
			    title_si = :titleSi,
			    text_en = :textEn,
			    text_si = :textSi,
			    audience_role = :role,
			    starts_on = :startsOn,
			    ends_on = :endsOn,
			    version = version + 1,
			    updated_at = :now
			where id = :id
			""";

	private final JdbcClient jdbc;

	AnnouncementQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** What a user with these roles and districts sees on this day, the newest first. */
	public List<AnnouncementRow> findShown(LocalDate today, Collection<AudienceRole> roles,
			Collection<Short> districtIds) {
		// "in ()" is not valid SQL, so each list gets a value that matches nothing
		List<String> roleNames = new ArrayList<>(roles.stream().map(AudienceRole::name).toList());
		roleNames.add("NONE");
		List<Integer> districts = new ArrayList<>(districtIds.stream().map(Short::intValue).toList());
		districts.add(0);
		return this.jdbc.sql(SELECT_SHOWN)
			.param("today", today)
			.param("roles", roleNames)
			.param("districtIds", districts)
			.param("max", SHOWN_MAX)
			.query((row, number) -> toRow(row))
			.list();
	}

	/** One page of all announcements, the latest first day first. */
	public List<AnnouncementRow> findPage(int size, long offset) {
		return this.jdbc.sql(SELECT_PAGE)
			.param("size", size)
			.param("offset", offset)
			.query((row, number) -> toRow(row))
			.list();
	}

	public long count() {
		return this.jdbc.sql("select count(*) from announcements").query(Long.class).single();
	}

	/**
	 * One announcement, locked until the transaction ends, so two administrators never
	 * change it at the same time.
	 */
	public Optional<AnnouncementRow> findForUpdate(long id) {
		return this.jdbc.sql(SELECT + "where a.id = :id for update of a")
			.param("id", id)
			.query((row, number) -> toRow(row))
			.optional();
	}

	public long insert(AnnouncementContent content, long authorId, Instant now) {
		long id = withContent(this.jdbc.sql(INSERT), content, now).param("authorId", authorId)
			.query(Long.class)
			.single();
		addDistricts(id, content.districtIds());
		return id;
	}

	public void update(long id, AnnouncementContent content, Instant now) {
		withContent(this.jdbc.sql(UPDATE), content, now).param("id", id).update();
		this.jdbc.sql("delete from announcement_districts where announcement_id = :id").param("id", id).update();
		addDistricts(id, content.districtIds());
	}

	/** Ends an announcement at this moment. */
	public void end(long id, Instant now) {
		this.jdbc.sql("""
				update announcements
				set ended_at = :now, version = version + 1, updated_at = :now
				where id = :id
				""").param("id", id).param("now", now.atOffset(ZoneOffset.UTC)).update();
	}

	private void addDistricts(long id, Collection<Integer> districtIds) {
		for (Integer districtId : districtIds) {
			this.jdbc.sql("insert into announcement_districts (announcement_id, district_id) values (:id, :districtId)")
				.param("id", id)
				.param("districtId", districtId)
				.update();
		}
	}

	private static JdbcClient.StatementSpec withContent(JdbcClient.StatementSpec statement, AnnouncementContent content,
			Instant now) {
		AudienceRole role = content.role();
		return statement.param("titleEn", content.titleEn())
			.param("titleSi", content.titleSi())
			.param("textEn", content.textEn())
			.param("textSi", content.textSi())
			.param("role", (role != null) ? role.name() : null, Types.VARCHAR)
			.param("startsOn", content.startsOn())
			.param("endsOn", content.endsOn())
			.param("now", now.atOffset(ZoneOffset.UTC));
	}

	private static AnnouncementRow toRow(ResultSet row) throws SQLException {
		String role = row.getString("audience_role");
		List<Integer> districtIds = Stream.of((Integer[]) row.getArray("district_ids").getArray()).toList();
		AnnouncementContent content = new AnnouncementContent(row.getString("title_en"), row.getString("title_si"),
				row.getString("text_en"), row.getString("text_si"), (role != null) ? AudienceRole.valueOf(role) : null,
				districtIds, row.getObject("starts_on", LocalDate.class), row.getObject("ends_on", LocalDate.class));
		return new AnnouncementRow(row.getLong("id"), content, instant(row, "ended_at"), row.getInt("version"),
				instant(row, "created_at"), instant(row, "updated_at"));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		OffsetDateTime time = row.getObject(column, OffsetDateTime.class);
		return (time != null) ? time.toInstant() : null;
	}

}
