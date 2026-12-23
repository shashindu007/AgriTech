package lk.agritech.connect.accounts.internal.repository;

import java.util.List;
import java.util.Optional;

import lk.agritech.connect.accounts.internal.domain.Role;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for user accounts, with plain SQL. Values from the user are always
 * parameters, never part of the SQL text (SQL injection).
 */
@Repository
public class UserQueries {

	private static final String EMAIL_TAKEN = """
			select exists (select 1 from users where lower(email) = lower(:email))
			""";

	private static final String DISTRICTS = """
			select id, name_en, name_si, name_ta from districts where is_active order by id
			""";

	private static final String DISTRICT_EXISTS = """
			select exists (select 1 from districts where id = :id and is_active)
			""";

	/**
	 * Someone who registered with the same email a moment ago is skipped by the unique
	 * index instead of failing with an error; the caller then answers 409.
	 */
	private static final String INSERT_USER = """
			insert into users (full_name, email, password_hash, preferred_language)
			values (:fullName, :email, :passwordHash, :language)
			on conflict ((lower(email))) do nothing
			returning id
			""";

	private static final String INSERT_ROLE = """
			insert into user_roles (user_id, role_id) values (:userId, :roleId)
			""";

	private static final String INSERT_FARMER_PROFILE = """
			insert into farmer_profiles (user_id, district_id) values (:userId, :districtId)
			""";

	private final JdbcClient jdbc;

	UserQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Whether an account already uses this email, in any upper or lower case. */
	public boolean emailTaken(String email) {
		return Boolean.TRUE.equals(this.jdbc.sql(EMAIL_TAKEN).param("email", email).query(Boolean.class).single());
	}

	/** The districts still offered, in the official order, for the sign-up form. */
	public List<District> districts() {
		return this.jdbc.sql(DISTRICTS)
			.query((row, number) -> new District(row.getShort("id"), row.getString("name_en"), row.getString("name_si"),
					row.getString("name_ta")))
			.list();
	}

	/**
	 * Whether this district exists and is still offered (an administrator can deactivate
	 * one).
	 */
	public boolean districtExists(int districtId) {
		return Boolean.TRUE
			.equals(this.jdbc.sql(DISTRICT_EXISTS).param("id", districtId).query(Boolean.class).single());
	}

	/**
	 * Saves a new user.
	 * @return the new ID, or empty when the email was taken in the meantime
	 */
	public Optional<Long> insertUser(String fullName, String email, String passwordHash, String language) {
		return this.jdbc.sql(INSERT_USER)
			.param("fullName", fullName)
			.param("email", email)
			.param("passwordHash", passwordHash)
			.param("language", language)
			.query(Long.class)
			.optional();
	}

	public void addRole(long userId, Role role) {
		this.jdbc.sql(INSERT_ROLE).param("userId", userId).param("roleId", role.id()).update();
	}

	public void insertFarmerProfile(long userId, int districtId) {
		this.jdbc.sql(INSERT_FARMER_PROFILE).param("userId", userId).param("districtId", districtId).update();
	}

	/** A district; {@code nameTa} is null until the Tamil name is checked. */
	public record District(short id, String nameEn, String nameSi, String nameTa) {

	}

}
