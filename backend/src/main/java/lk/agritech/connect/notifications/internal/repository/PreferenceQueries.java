package lk.agritech.connect.notifications.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.internal.domain.DeliveryChannel;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Which notifications users want (ATC-086, ATC-087, ATC-088), with plain SQL. No row
 * means {@link SavedChoice#NONE}.
 */
@Repository
public class PreferenceQueries {

	private static final String FIND_ALL = """
			select type, in_app_enabled, email_enabled, push_enabled from notification_preferences
			where user_id = :userId
			""";

	private static final String FIND = FIND_ALL + " and type = :type";

	/** Without a choice for email or push, the saved one stays. */
	private static final String SAVE = """
			insert into notification_preferences as saved (user_id, type, in_app_enabled, email_enabled, push_enabled)
			values (:userId, :type, :inApp, coalesce(:email, false), coalesce(:push, true))
			on conflict (user_id, type) do update
			set in_app_enabled = excluded.in_app_enabled,
			    email_enabled = coalesce(:email, saved.email_enabled),
			    push_enabled = coalesce(:push, saved.push_enabled),
			    updated_at = now()
			""";

	private static final String STOP_EMAILS = """
			update notification_preferences set email_enabled = false, updated_at = now()
			where user_id = :userId and email_enabled
			""";

	private final JdbcClient jdbc;

	PreferenceQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Only the types this user made a choice for. */
	public Map<NotificationType, SavedChoice> findAll(long userId) {
		Map<NotificationType, SavedChoice> saved = new EnumMap<>(NotificationType.class);
		this.jdbc.sql(FIND_ALL).param("userId", userId).query((row) -> {
			saved.put(NotificationType.valueOf(row.getString("type")), choice(row));
		});
		return saved;
	}

	public Optional<SavedChoice> find(long userId, NotificationType type) {
		return this.jdbc.sql(FIND)
			.param("userId", userId)
			.param("type", type.name())
			.query((row, number) -> choice(row))
			.optional();
	}

	/**
	 * @param email null keeps what is saved
	 * @param push null keeps what is saved
	 */
	public void save(long userId, NotificationType type, boolean inApp, Boolean email, Boolean push) {
		this.jdbc.sql(SAVE)
			.param("userId", userId)
			.param("type", type.name())
			.param("inApp", inApp)
			.param("email", email, Types.BOOLEAN)
			.param("push", push, Types.BOOLEAN)
			.update();
	}

	/** No more email of any type. The choices for the app stay. */
	public void stopEmails(long userId) {
		this.jdbc.sql(STOP_EMAILS).param("userId", userId).update();
	}

	private static SavedChoice choice(ResultSet row) throws SQLException {
		return new SavedChoice(row.getBoolean("in_app_enabled"), row.getBoolean("email_enabled"),
				row.getBoolean("push_enabled"));
	}

	/** What a user chose for one type. */
	public record SavedChoice(boolean inApp, boolean email, boolean push) {

		/**
		 * Before the user chooses. Push is on, because nothing arrives until the user
		 * turns on a browser.
		 */
		public static final SavedChoice NONE = new SavedChoice(true, false, true);

		/** Whether it may leave the app this way. */
		public boolean on(DeliveryChannel channel) {
			return switch (channel) {
				case EMAIL -> this.email;
				case PUSH -> this.push;
			};
		}

	}

}
