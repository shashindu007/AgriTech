package lk.agritech.connect.accounts.internal.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * One-time codes sent by email (ATC-003), with plain SQL. Only the hash of a code is ever
 * stored or looked up.
 */
@Repository
public class VerificationCodeQueries {

	/** The purpose of a password reset link. */
	public static final String PASSWORD_RESET = "PASSWORD_RESET";

	private static final String INSERT = """
			insert into verification_codes (user_id, purpose, code_hash, created_at, expires_at)
			values (:userId, :purpose, :hash, :now, :expiresAt)
			""";

	private static final String COUNT_SINCE = """
			select count(*) from verification_codes
			where user_id = :userId and purpose = :purpose and created_at > :since
			""";

	private static final String DELETE_OLDER = """
			delete from verification_codes where user_id = :userId and purpose = :purpose and created_at < :before
			""";

	private static final String FIND = """
			select id, user_id, expires_at, used_at from verification_codes
			where code_hash = :hash and purpose = :purpose
			""";

	private static final String FIND_LOCKED = FIND + " for update";

	private static final String USE_ALL = """
			update verification_codes set used_at = :now
			where user_id = :userId and purpose = :purpose and used_at is null
			""";

	private final JdbcClient jdbc;

	VerificationCodeQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public void insert(long userId, String purpose, String hash, Instant now, Instant expiresAt) {
		this.jdbc.sql(INSERT)
			.param("userId", userId)
			.param("purpose", purpose)
			.param("hash", hash)
			.param("now", Timestamp.from(now))
			.param("expiresAt", Timestamp.from(expiresAt))
			.update();
	}

	/** How many codes the user got after this moment, used or not. */
	public int countSince(long userId, String purpose, Instant since) {
		return this.jdbc.sql(COUNT_SINCE)
			.param("userId", userId)
			.param("purpose", purpose)
			.param("since", Timestamp.from(since))
			.query(Integer.class)
			.single();
	}

	/**
	 * Codes that can never be used or counted again, so the table does not keep growing.
	 */
	public void deleteOlderThan(long userId, String purpose, Instant before) {
		this.jdbc.sql(DELETE_OLDER)
			.param("userId", userId)
			.param("purpose", purpose)
			.param("before", Timestamp.from(before))
			.update();
	}

	/** The code with this hash, without a lock: only to know whose it is. */
	public Optional<CodeRow> find(String hash, String purpose) {
		return query(FIND, hash, purpose);
	}

	/**
	 * The code again, locked until the end of the transaction, so it is used only once.
	 */
	public Optional<CodeRow> findLocked(String hash, String purpose) {
		return query(FIND_LOCKED, hash, purpose);
	}

	/** Ends every open code of the user, so an older link stops working too. */
	public void useAll(long userId, String purpose, Instant now) {
		this.jdbc.sql(USE_ALL)
			.param("userId", userId)
			.param("purpose", purpose)
			.param("now", Timestamp.from(now))
			.update();
	}

	private Optional<CodeRow> query(String sql, String hash, String purpose) {
		return this.jdbc.sql(sql).param("hash", hash).param("purpose", purpose).query((row, number) -> {
			Timestamp usedAt = row.getTimestamp("used_at");
			return new CodeRow(row.getLong("id"), row.getLong("user_id"), row.getTimestamp("expires_at").toInstant(),
					(usedAt != null) ? usedAt.toInstant() : null);
		}).optional();
	}

	/**
	 * A one-time code.
	 *
	 * @param usedAt when it was used, or {@code null}
	 */
	public record CodeRow(long id, long userId, Instant expiresAt, Instant usedAt) {

		/** Whether it can still be used at this moment. */
		public boolean usableAt(Instant now) {
			return this.usedAt == null && this.expiresAt.isAfter(now);
		}

	}

}
