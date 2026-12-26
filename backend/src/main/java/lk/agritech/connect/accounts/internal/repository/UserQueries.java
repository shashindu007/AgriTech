package lk.agritech.connect.accounts.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

	private static final String FIND_BY_EMAIL = """
			select id, full_name, email, preferred_language, status, password_hash
			from users where lower(email) = lower(:email)
			""";

	private static final String FIND_BY_ID = """
			select id, full_name, email, preferred_language, status, password_hash from users where id = :id
			""";

	private static final String NAMES = """
			select id, full_name from users where id in (:ids)
			""";

	/**
	 * "No key" keeps rows that point to this user (plots, crops) free to be saved
	 * meanwhile.
	 */
	private static final String LOCK = """
			select id from users where id = :id for no key update
			""";

	private static final String ROLES = """
			select r.code from user_roles ur join roles r on r.id = ur.role_id where ur.user_id = :userId order by r.id
			""";

	/**
	 * One row that every change of an administrator role must lock first, so two
	 * administrators cannot remove each other at the same moment.
	 */
	private static final String LOCK_ADMIN_ROLE = """
			select id from roles where code = 'ADMIN' for no key update
			""";

	private static final String OTHER_ADMIN_EXISTS = """
			select exists (select 1 from user_roles ur
			                        join roles r on r.id = ur.role_id
			                        join users u on u.id = ur.user_id
			               where r.code = 'ADMIN' and u.status = 'ACTIVE' and u.id <> :userId)
			""";

	private static final String GRANT_ROLE = """
			insert into user_roles (user_id, role_id, granted_by) values (:userId, :roleId, :grantedBy)
			on conflict do nothing
			""";

	private static final String REMOVE_ROLE = """
			delete from user_roles where user_id = :userId and role_id = :roleId
			""";

	private static final String SET_FULL_NAME = """
			update users set full_name = :fullName, updated_at = now() where id = :id
			""";

	private static final String SET_LANGUAGE = """
			update users set preferred_language = :language, updated_at = now() where id = :id
			""";

	private static final String SET_PASSWORD_HASH = """
			update users set password_hash = :passwordHash, updated_at = now() where id = :id
			""";

	private static final String SET_LAST_LOGIN = """
			update users set last_login_at = :now where id = :id
			""";

	/** Also for a deleted account. An ID without an account is not blocked. */
	private static final String IS_BLOCKED = """
			select exists (select 1 from users where id = :id and status <> 'ACTIVE')
			""";

	private static final String CHANGE_STATUS = """
			update users set status = :next, updated_at = now() where id = :id and status = :now
			""";

	private static final String FIND_ALL = """
			select id, full_name, email, preferred_language, status, password_hash from users where id in (:ids)
			""";

	/** A suspended user cannot change anything, so updated_at is when it happened. */
	private static final String FIND_SUSPENDED = """
			select id from users where status = 'SUSPENDED' order by updated_at desc, id desc
			limit :limit offset :offset
			""";

	private static final String COUNT_SUSPENDED = "select count(*) from users where status = 'SUSPENDED'";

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

	/** The account with this email, in any upper or lower case. */
	public Optional<UserRow> findByEmail(String email) {
		return this.jdbc.sql(FIND_BY_EMAIL).param("email", email).query(UserQueries::toUser).optional();
	}

	public Optional<UserRow> findById(long id) {
		return this.jdbc.sql(FIND_BY_ID).param("id", id).query(UserQueries::toUser).optional();
	}

	/** The name of each user that exists; the caller gives at least one ID. */
	public Map<Long, String> names(Collection<Long> ids) {
		Map<Long, String> names = new HashMap<>();
		this.jdbc.sql(NAMES).param("ids", ids).query((row) -> {
			names.put(row.getLong("id"), row.getString("full_name"));
		});
		return names;
	}

	/**
	 * Lets only one transaction at a time change the sessions or roles of this user.
	 * Until the end of the transaction the others wait here.
	 */
	public void lock(long id) {
		this.jdbc.sql(LOCK).param("id", id).query(Long.class).optional();
	}

	public boolean isBlocked(long id) {
		return this.jdbc.sql(IS_BLOCKED).param("id", id).query(Boolean.class).single();
	}

	/**
	 * @return {@code false} when the account is not active
	 */
	public boolean suspend(long id) {
		return changeStatus(id, "ACTIVE", "SUSPENDED");
	}

	/**
	 * @return {@code false} when the account is not suspended
	 */
	public boolean liftSuspension(long id) {
		return changeStatus(id, "SUSPENDED", "ACTIVE");
	}

	private boolean changeStatus(long id, String now, String next) {
		return this.jdbc.sql(CHANGE_STATUS).param("id", id).param("now", now).param("next", next).update() > 0;
	}

	/** The accounts that exist; the caller gives at least one ID. */
	public List<UserRow> findAll(Collection<Long> ids) {
		return this.jdbc.sql(FIND_ALL).param("ids", ids).query(UserQueries::toUser).list();
	}

	/** The IDs of suspended accounts, the newest first. */
	public List<Long> findSuspended(int limit, long offset) {
		return this.jdbc.sql(FIND_SUSPENDED).param("limit", limit).param("offset", offset).query(Long.class).list();
	}

	public long countSuspended() {
		return this.jdbc.sql(COUNT_SUSPENDED).query(Long.class).single();
	}

	public void setFullName(long id, String fullName) {
		this.jdbc.sql(SET_FULL_NAME).param("id", id).param("fullName", fullName).update();
	}

	/** Role names such as {@code FARMER}, in the order of the roles table. */
	public List<String> roles(long userId) {
		return this.jdbc.sql(ROLES).param("userId", userId).query(String.class).list();
	}

	/** Waits until no other transaction is changing who is an administrator. */
	public void lockAdminRole() {
		this.jdbc.sql(LOCK_ADMIN_ROLE).query(Long.class).single();
	}

	/** Whether someone else than this user can still sign in as an administrator. */
	public boolean otherAdminExists(long userId) {
		return Boolean.TRUE
			.equals(this.jdbc.sql(OTHER_ADMIN_EXISTS).param("userId", userId).query(Boolean.class).single());
	}

	/**
	 * @param grantedBy the administrator who gives the role
	 */
	public void grantRole(long userId, Role role, long grantedBy) {
		this.jdbc.sql(GRANT_ROLE)
			.param("userId", userId)
			.param("roleId", role.id())
			.param("grantedBy", grantedBy)
			.update();
	}

	public void removeRole(long userId, Role role) {
		this.jdbc.sql(REMOVE_ROLE).param("userId", userId).param("roleId", role.id()).update();
	}

	/**
	 * @param language SI, EN or TA
	 */
	public void setLanguage(long id, String language) {
		this.jdbc.sql(SET_LANGUAGE).param("id", id).param("language", language).update();
	}

	/**
	 * @param passwordHash the BCrypt hash of the new password, never the password
	 */
	public void setPasswordHash(long id, String passwordHash) {
		this.jdbc.sql(SET_PASSWORD_HASH).param("id", id).param("passwordHash", passwordHash).update();
	}

	public void setLastLogin(long id, Instant now) {
		this.jdbc.sql(SET_LAST_LOGIN).param("id", id).param("now", Timestamp.from(now)).update();
	}

	private static UserRow toUser(ResultSet row, int number) throws SQLException {
		return new UserRow(row.getLong("id"), row.getString("full_name"), row.getString("email"),
				row.getString("preferred_language"), "ACTIVE".equals(row.getString("status")),
				row.getString("password_hash"));
	}

	/**
	 * A user account.
	 *
	 * @param active {@code false} when the account is suspended or deleted
	 * @param passwordHash the BCrypt hash, only for checking a password
	 */
	public record UserRow(long id, String fullName, String email, String preferredLanguage, boolean active,
			String passwordHash) {

		/** Never print the hash or personal data, for example in a log line. */
		@Override
		public String toString() {
			return "UserRow[id=" + this.id + ", active=" + this.active + "]";
		}

	}

	/** A district; {@code nameTa} is null until the Tamil name is checked. */
	public record District(short id, String nameEn, String nameSi, String nameTa) {

	}

}
