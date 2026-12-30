package lk.agritech.connect.notifications.internal.repository;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The code in the unsubscribe link of a user (ATC-087), with plain SQL. */
@Repository
public class UnsubscribeCodeQueries {

	/** The first code of a user stays, so the link in an old email always works. */
	private static final String SAVE_IF_NEW = """
			insert into email_unsubscribe_codes (user_id, code) values (:userId, :code)
			on conflict (user_id) do nothing
			""";

	private static final String FIND_CODE = "select code from email_unsubscribe_codes where user_id = :userId";

	private static final String FIND_USER = "select user_id from email_unsubscribe_codes where code = :code";

	private final JdbcClient jdbc;

	UnsubscribeCodeQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param newCode saved when this user has no code yet
	 */
	public String codeOf(long userId, String newCode) {
		this.jdbc.sql(SAVE_IF_NEW).param("userId", userId).param("code", newCode).update();
		return this.jdbc.sql(FIND_CODE).param("userId", userId).query(String.class).single();
	}

	public Optional<Long> findUser(String code) {
		return this.jdbc.sql(FIND_USER).param("code", code).query(Long.class).optional();
	}

}
