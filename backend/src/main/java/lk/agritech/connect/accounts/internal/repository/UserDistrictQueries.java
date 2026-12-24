package lk.agritech.connect.accounts.internal.repository;

import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads the districts in the profiles of a user (ATC-095). */
@Repository
public class UserDistrictQueries {

	private static final String SELECT = "select district_id from farmer_profiles where user_id = :userId";

	private final JdbcClient jdbc;

	UserDistrictQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public Set<Short> find(long userId) {
		return this.jdbc.sql(SELECT).param("userId", userId).query(Short.class).set();
	}

}
