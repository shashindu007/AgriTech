package lk.agritech.connect.accounts.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for signed-in sessions (ATC-002), with plain SQL. Knows only the hash of
 * a refresh token, never the token.
 */
@Repository
public class SessionQueries {

	private static final String FIND = """
			select id, user_id, family_id, expires_at, family_expires_at, replaced_at, ended_at
			from sessions where token_hash = :tokenHash
			""";

	private static final String INSERT = """
			insert into sessions (user_id, family_id, token_hash, created_at, expires_at, family_expires_at)
			values (:userId, :familyId, :tokenHash, :now, :expiresAt, :familyExpiresAt)
			""";

	private static final String MARK_REPLACED = """
			update sessions set replaced_at = :now where id = :id and replaced_at is null
			""";

	private static final String END_FAMILY = """
			update sessions set ended_at = :now where family_id = :familyId and ended_at is null
			""";

	private static final String END_ALL = """
			update sessions set ended_at = :now where user_id = :userId and ended_at is null
			""";

	private static final String DELETE_EXPIRED = """
			delete from sessions where user_id = :userId and expires_at <= :now
			""";

	private final JdbcClient jdbc;

	SessionQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public Optional<SessionRow> find(String tokenHash) {
		return this.jdbc.sql(FIND).param("tokenHash", tokenHash).query(SessionQueries::toRow).optional();
	}

	public void insert(long userId, UUID familyId, String tokenHash, Instant now, Instant expiresAt,
			Instant familyExpiresAt) {
		this.jdbc.sql(INSERT)
			.param("userId", userId)
			.param("familyId", familyId)
			.param("tokenHash", tokenHash)
			.param("now", Timestamp.from(now))
			.param("expiresAt", Timestamp.from(expiresAt))
			.param("familyExpiresAt", Timestamp.from(familyExpiresAt))
			.update();
	}

	/** The first replacement counts; a second one in the same moment changes nothing. */
	public void markReplaced(long id, Instant now) {
		this.jdbc.sql(MARK_REPLACED).param("id", id).param("now", Timestamp.from(now)).update();
	}

	/** Ends one sign-in on one device. */
	public void endFamily(UUID familyId, Instant now) {
		this.jdbc.sql(END_FAMILY).param("familyId", familyId).param("now", Timestamp.from(now)).update();
	}

	/** Ends every session of the user, on every device. */
	public void endAll(long userId, Instant now) {
		this.jdbc.sql(END_ALL).param("userId", userId).param("now", Timestamp.from(now)).update();
	}

	/** Rows that can never be used again, so the table does not keep growing. */
	public void deleteExpired(long userId, Instant now) {
		this.jdbc.sql(DELETE_EXPIRED).param("userId", userId).param("now", Timestamp.from(now)).update();
	}

	private static SessionRow toRow(ResultSet row, int number) throws SQLException {
		return new SessionRow(row.getLong("id"), row.getLong("user_id"), row.getObject("family_id", UUID.class),
				row.getTimestamp("expires_at").toInstant(), row.getTimestamp("family_expires_at").toInstant(),
				toInstant(row.getTimestamp("replaced_at")), toInstant(row.getTimestamp("ended_at")));
	}

	private static Instant toInstant(Timestamp value) {
		return (value != null) ? value.toInstant() : null;
	}

	/**
	 * One refresh token.
	 *
	 * @param replacedAt when a newer token took its place, or {@code null}
	 * @param endedAt when the session was ended, or {@code null}
	 */
	public record SessionRow(long id, long userId, UUID familyId, Instant expiresAt, Instant familyExpiresAt,
			Instant replacedAt, Instant endedAt) {

	}

}
