package lk.agritech.connect.notifications.internal.repository;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The browsers of a user that get push messages (ATC-088), with plain SQL. */
@Repository
public class PushSubscriptionQueries {

	/** The same browser with another user: it belongs to the new one from now on. */
	private static final String SAVE = """
			insert into push_subscriptions (user_id, endpoint, p256dh, auth)
			values (:userId, :endpoint, :p256dh, :auth)
			on conflict (endpoint) do update
			set user_id = excluded.user_id, p256dh = excluded.p256dh, auth = excluded.auth, updated_at = now()
			""";

	private static final String KEEP_NEWEST = """
			delete from push_subscriptions
			where id in (
				select id from push_subscriptions where user_id = :userId order by updated_at desc, id desc offset :most)
			""";

	private static final String DELETE = """
			delete from push_subscriptions where endpoint = :endpoint and user_id = :userId
			""";

	private static final String FIND_ALL = """
			select id, endpoint, p256dh, auth from push_subscriptions where user_id = :userId order by updated_at desc
			""";

	private static final String FORGET = """
			delete from push_subscriptions where id = :id
			""";

	private final JdbcClient jdbc;

	PushSubscriptionQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public void save(long userId, String endpoint, String p256dh, String auth) {
		this.jdbc.sql(SAVE)
			.param("userId", userId)
			.param("endpoint", endpoint)
			.param("p256dh", p256dh)
			.param("auth", auth)
			.update();
	}

	/** Deletes the oldest ones, which are often from browsers that are gone. */
	public void keepNewest(long userId, int most) {
		this.jdbc.sql(KEEP_NEWEST).param("userId", userId).param("most", most).update();
	}

	public void delete(long userId, String endpoint) {
		this.jdbc.sql(DELETE).param("userId", userId).param("endpoint", endpoint).update();
	}

	public List<Browser> findAll(long userId) {
		return this.jdbc.sql(FIND_ALL)
			.param("userId", userId)
			.query((row, number) -> new Browser(row.getLong("id"), row.getString("endpoint"), row.getString("p256dh"),
					row.getString("auth")))
			.list();
	}

	/** For a browser that its push service does not know any more. */
	public void forget(long id) {
		this.jdbc.sql(FORGET).param("id", id).update();
	}

	/**
	 * Where to send a push message.
	 *
	 * @param endpoint a secret address: whoever has it can reach the browser
	 * @param p256dh the public key of the browser
	 * @param auth the secret of the browser
	 */
	public record Browser(long id, String endpoint, String p256dh, String auth) {

		/** Never prints the address or the secret, for example in a log line. */
		@Override
		public String toString() {
			return "Browser[id=" + this.id + "]";
		}

	}

}
