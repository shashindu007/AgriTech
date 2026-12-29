package lk.agritech.connect.notifications.internal.repository;

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.internal.domain.DeliveryStatus;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Emails that have to leave the app (ATC-087), with plain SQL. */
@Repository
public class DeliveryQueries {

	private static final TypeReference<Map<String, String>> PARAMS = new TypeReference<>() {
	};

	private static final String ADD_EMAIL = """
			insert into notification_deliveries (notification_id, channel) values (:notificationId, 'EMAIL')
			""";

	/**
	 * Takes one row that is due. "Skip locked": two servers never take the same row. The
	 * row stays WAITING with a later time, so it is tried again when the server stops
	 * before the result is saved.
	 */
	private static final String CLAIM = """
			update notification_deliveries d
			set attempts = d.attempts + 1, last_attempt_at = :now, next_attempt_at = :until
			from notifications n
			where n.id = d.notification_id
			  and d.id = (select id from notification_deliveries
			              where status = 'WAITING' and next_attempt_at <= :now
			              order by next_attempt_at, id
			              limit 1
			              for update skip locked)
			returning d.id, d.attempts, n.user_id, n.type, n.params, n.link, n.created_at
			""";

	private static final String FINISH = """
			update notification_deliveries set status = :status, last_error = :error where id = :id
			""";

	private static final String TRY_AGAIN = """
			update notification_deliveries set next_attempt_at = :at, last_error = :error where id = :id
			""";

	private static final String COUNT_SENT = """
			select count(*)
			from notifications n
			join notification_deliveries d on d.notification_id = n.id
			where n.user_id = :userId and d.status = 'SENT' and d.last_attempt_at > :since
			""";

	private final JdbcClient jdbc;

	private final JsonMapper json;

	DeliveryQueries(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	/** This notification also goes out by email. */
	public void addEmail(long notificationId) {
		this.jdbc.sql(ADD_EMAIL).param("notificationId", notificationId).update();
	}

	/**
	 * @param until when another run may take it, if we never save a result
	 */
	public Optional<DueEmail> claim(Instant now, Instant until) {
		return this.jdbc.sql(CLAIM)
			.param("now", at(now))
			.param("until", at(until))
			.query((row, number) -> new DueEmail(row.getLong("id"), row.getInt("attempts"), row.getLong("user_id"),
					NotificationType.valueOf(row.getString("type")),
					this.json.readValue(row.getString("params"), PARAMS), row.getString("link"),
					row.getObject("created_at", OffsetDateTime.class).toInstant()))
			.optional();
	}

	/** How many emails this user got after a moment. */
	public int countSent(long userId, Instant since) {
		return this.jdbc.sql(COUNT_SENT)
			.param("userId", userId)
			.param("since", at(since))
			.query(Integer.class)
			.single();
	}

	/**
	 * @param error the kind of problem, or null
	 */
	public void finish(long id, DeliveryStatus status, String error) {
		this.jdbc.sql(FINISH)
			.param("id", id)
			.param("status", status.name())
			.param("error", error, Types.VARCHAR)
			.update();
	}

	public void tryAgain(long id, Instant at, String error) {
		this.jdbc.sql(TRY_AGAIN).param("id", id).param("at", at(at)).param("error", error).update();
	}

	private static OffsetDateTime at(Instant moment) {
		return moment.atOffset(ZoneOffset.UTC);
	}

	/**
	 * An email to send now.
	 *
	 * @param attempts how often it was tried, this time included
	 * @param createdAt when the news was new
	 */
	public record DueEmail(long id, int attempts, long userId, NotificationType type, Map<String, String> params,
			String link, Instant createdAt) {

	}

}
