package lk.agritech.connect.notifications.internal.repository;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.notifications.NotificationType;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Which notifications users want (ATC-086), with plain SQL. No row means that the type is
 * on.
 */
@Repository
public class PreferenceQueries {

	private static final String FIND_SWITCHED_OFF = """
			select type from notification_preferences where user_id = :userId and not in_app_enabled
			""";

	private static final String IS_SWITCHED_OFF = """
			select exists (select 1 from notification_preferences
			               where user_id = :userId and type = :type and not in_app_enabled)
			""";

	private static final String SAVE = """
			insert into notification_preferences (user_id, type, in_app_enabled)
			values (:userId, :type, :inApp)
			on conflict (user_id, type) do update set in_app_enabled = excluded.in_app_enabled, updated_at = now()
			""";

	private final JdbcClient jdbc;

	PreferenceQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The types this user does not want. */
	public Set<NotificationType> findSwitchedOff(long userId) {
		List<NotificationType> types = this.jdbc.sql(FIND_SWITCHED_OFF)
			.param("userId", userId)
			.query((row, number) -> NotificationType.valueOf(row.getString("type")))
			.list();
		return types.isEmpty() ? EnumSet.noneOf(NotificationType.class) : EnumSet.copyOf(types);
	}

	public boolean isSwitchedOff(long userId, NotificationType type) {
		return this.jdbc.sql(IS_SWITCHED_OFF)
			.param("userId", userId)
			.param("type", type.name())
			.query(Boolean.class)
			.single();
	}

	public void save(long userId, NotificationType type, boolean inApp) {
		this.jdbc.sql(SAVE).param("userId", userId).param("type", type.name()).param("inApp", inApp).update();
	}

}
