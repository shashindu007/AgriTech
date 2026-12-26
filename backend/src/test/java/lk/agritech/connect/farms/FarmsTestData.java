package lk.agritech.connect.farms;

import java.math.BigDecimal;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Made-up users, farms and plots for the farms tests (docs/rules/README.md: no real
 * people or farm locations).
 */
public class FarmsTestData {

	private final JdbcTemplate jdbc;

	private int users;

	public FarmsTestData(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Deletes in foreign-key order: plot history, plots, farms, then the accounts rows.
	 */
	public void deleteAll() {
		this.jdbc.update("delete from plot_changes");
		this.jdbc.update("delete from plots");
		this.jdbc.update("delete from farms");
		this.jdbc.update("delete from farmer_profiles");
		this.jdbc.update("delete from user_roles");
		this.jdbc.update("delete from users");
	}

	/**
	 * @return the ID of a new user who can own farms
	 */
	public long farmer() {
		this.users++;
		return this.jdbc.queryForObject("""
				insert into users (full_name, email, password_hash)
				values (?, ?, 'not-a-real-hash') returning id
				""", Long.class, "Test Farmer " + this.users, "test.farmer" + this.users + "@example.com");
	}

	/**
	 * @return the ID of a new farm in Kandy (district 4)
	 */
	public long farm(long ownerId, String name) {
		return this.jdbc.queryForObject(
				"insert into farms (farmer_id, name, district_id) values (?, ?, 4) returning id", Long.class, ownerId,
				name);
	}

	/**
	 * @return the ID of a new plot of 1 acre
	 */
	public long plot(long farmId, String name) {
		return this.jdbc.queryForObject("""
				insert into plots (farm_id, name, area_value, area_unit_id, area_sq_m)
				values (?, ?, 1, 1, 4046.86) returning id
				""", Long.class, farmId, name);
	}

	public BigDecimal areaSqM(long plotId) {
		return this.jdbc.queryForObject("select area_sq_m from plots where id = ?", BigDecimal.class, plotId);
	}

}
