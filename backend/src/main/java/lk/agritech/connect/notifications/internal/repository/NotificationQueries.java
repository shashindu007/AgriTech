package lk.agritech.connect.notifications.internal.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.notifications.NewNotification;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for notifications, with plain SQL. Every query is limited to one user, so
 * a notification of someone else is simply not found.
 */
@Repository
public class NotificationQueries {

	private static final TypeReference<Map<String, String>> PARAMS = new TypeReference<>() {
	};

	private static final String INSERT = """
			insert into notifications (user_id, type, params, link, event_key)
			values (:userId, :type, cast(:params as jsonb), :link, :eventKey)
			on conflict (user_id, event_key) do nothing
			returning id
			""";

	private static final String FIND_PAGE = """
			select id, type, params, link, created_at, read_at is not null as is_read
			from notifications where user_id = :userId
			order by id desc limit :limit offset :offset
			""";

	private static final String COUNT = "select count(*) from notifications where user_id = :userId";

	private static final String COUNT_UNREAD = COUNT + " and read_at is null";

	/** An older time is kept: the first time counts. */
	private static final String MARK_READ = """
			update notifications set read_at = coalesce(read_at, now()) where id = :id and user_id = :userId
			""";

	private static final String MARK_ALL_READ = """
			update notifications set read_at = now()
			where user_id = :userId and read_at is null and id <= :upToId
			""";

	private final JdbcClient jdbc;

	private final JsonMapper json;

	NotificationQueries(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	/**
	 * @return the new ID, or empty when the user got the same event before; then nothing
	 * is saved
	 */
	public Optional<Long> insert(NewNotification notification) {
		return this.jdbc.sql(INSERT)
			.param("userId", notification.userId())
			.param("type", notification.type().name())
			.param("params", this.json.writeValueAsString(notification.params()))
			.param("link", notification.link())
			.param("eventKey", notification.eventKey())
			.query(Long.class)
			.optional();
	}

	/** One page, the newest first. */
	public List<NotificationRow> findPage(long userId, int limit, long offset) {
		return this.jdbc.sql(FIND_PAGE)
			.param("userId", userId)
			.param("limit", limit)
			.param("offset", offset)
			.query((row, number) -> new NotificationRow(row.getLong("id"), row.getString("type"),
					this.json.readValue(row.getString("params"), PARAMS), row.getString("link"),
					row.getObject("created_at", OffsetDateTime.class).toInstant(), row.getBoolean("is_read")))
			.list();
	}

	public long count(long userId) {
		return this.jdbc.sql(COUNT).param("userId", userId).query(Long.class).single();
	}

	public long countUnread(long userId) {
		return this.jdbc.sql(COUNT_UNREAD).param("userId", userId).query(Long.class).single();
	}

	/**
	 * @return {@code false} when this user has no such notification
	 */
	public boolean markRead(long id, long userId) {
		return this.jdbc.sql(MARK_READ).param("id", id).param("userId", userId).update() > 0;
	}

	public void markAllRead(long userId, long upToId) {
		this.jdbc.sql(MARK_ALL_READ).param("userId", userId).param("upToId", upToId).update();
	}

	/** One saved notification. */
	public record NotificationRow(long id, String type, Map<String, String> params, String link, Instant createdAt,
			boolean read) {

	}

}
