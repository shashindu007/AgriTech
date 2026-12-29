package lk.agritech.connect.accounts.internal.repository;

import java.util.Map;
import java.util.TreeMap;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Counts accounts (ATC-096), with plain SQL. */
@Repository
public class AccountStatisticsQueries {

	private static final String COUNT = "select count(*) from users where status = 'ACTIVE'";

	private static final String COUNT_BY_ROLE = """
			select r.code, count(u.id) as accounts
			from roles r
			    left join user_roles ur on ur.role_id = r.id
			    left join users u on u.id = ur.user_id and u.status = 'ACTIVE'
			group by r.code
			""";

	private final JdbcClient jdbc;

	AccountStatisticsQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public long countActive() {
		return this.jdbc.sql(COUNT).query(Long.class).single();
	}

	/** Every role, also one that nobody has. */
	public Map<String, Long> countActiveByRole() {
		Map<String, Long> counts = new TreeMap<>();
		this.jdbc.sql(COUNT_BY_ROLE).query((row) -> {
			counts.put(row.getString("code"), row.getLong("accounts"));
		});
		return counts;
	}

}
