package lk.agritech.connect.accounts.internal.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;

import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.domain.VerificationStatus;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Database work for verification requests, with plain SQL. */
@Repository
public class VerificationQueries {

	private static final String LATEST = """
			select id, status, reason, requested_at from verification_requests
			where user_id = :userId and role_id = :roleId
			order by id desc limit 1
			""";

	/** Skipped when one is open or approved already (409 in the caller). */
	private static final String INSERT = """
			insert into verification_requests (user_id, role_id) values (:userId, :roleId)
			on conflict (user_id, role_id) where status in ('PENDING', 'APPROVED') do nothing
			returning id
			""";

	private static final String REMOVE_APPROVAL = """
			update verification_requests set status = 'REMOVED', decided_at = now()
			where user_id = :userId and role_id = :roleId and status = 'APPROVED'
			""";

	private final JdbcClient jdbc;

	VerificationQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The newest request, which is the state now; empty when the user never asked. */
	public Optional<RequestRow> latest(long userId, Role role) {
		return this.jdbc.sql(LATEST)
			.param("userId", userId)
			.param("roleId", role.id())
			.query((row, number) -> new RequestRow(row.getLong("id"),
					VerificationStatus.valueOf(row.getString("status")), row.getString("reason"),
					row.getObject("requested_at", OffsetDateTime.class).toInstant()))
			.optional();
	}

	/**
	 * @return the new ID, or empty when the user already has an open or approved request
	 */
	public Optional<Long> insert(long userId, Role role) {
		return this.jdbc.sql(INSERT).param("userId", userId).param("roleId", role.id()).query(Long.class).optional();
	}

	/**
	 * The user is not verified in this role any more. Does nothing when they were not.
	 */
	public void removeApproval(long userId, Role role) {
		this.jdbc.sql(REMOVE_APPROVAL).param("userId", userId).param("roleId", role.id()).update();
	}

	/** One verification request; {@code reason} is null when there is none. */
	public record RequestRow(long id, VerificationStatus status, String reason, Instant requestedAt) {

	}

}
