package lk.agritech.connect.accounts.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.accounts.ApprovedDealer;
import lk.agritech.connect.accounts.VerificationRequest;
import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.domain.VerificationStatus;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Database work for verification requests, with plain SQL. */
@Repository
public class VerificationQueries {

	private static final String LATEST = """
			select v.id, v.user_id, r.code, v.status, v.reason, v.requested_at
			from verification_requests v join roles r on r.id = v.role_id
			where v.user_id = :userId and r.code in (:roles)
			order by v.id desc limit 1
			""";

	private static final String FIND = """
			select v.id, v.user_id, r.code, v.status, v.reason, v.requested_at
			from verification_requests v join roles r on r.id = v.role_id
			where v.id = :id
			""";

	/** Skipped when one is open or approved already (409 in the caller). */
	private static final String INSERT = """
			insert into verification_requests (user_id, role_id) values (:userId, :roleId)
			on conflict (user_id, role_id) where status in ('PENDING', 'APPROVED') do nothing
			returning id
			""";

	private static final String DELETE_OPEN = """
			delete from verification_requests where user_id = :userId and role_id = :roleId and status = 'PENDING'
			""";

	private static final String REMOVE_APPROVAL = """
			update verification_requests set status = 'REMOVED', decided_at = now(), decided_by = :removedBy
			where user_id = :userId and role_id = :roleId and status = 'APPROVED'
			returning id
			""";

	private static final String DECIDE = """
			update verification_requests
			set status = :status, reason = :reason, decided_at = now(), decided_by = :decidedBy
			where id = :id and status = 'PENDING'
			""";

	private static final String ADD_FILE = """
			insert into verification_request_files (request_id, file_id) values (:requestId, :fileId)
			""";

	private static final String FILES = """
			select file_id from verification_request_files where request_id = :requestId order by file_id
			""";

	private static final String DETAILS = """
			select v.id, v.user_id, r.code, u.full_name, u.email, v.requested_at,
			       coalesce(d.business_name, b.business_name) as business_name, d.registration_number,
			       o.officer_number, o.service_area, f.village, f.farming_since,
			       coalesce(d.district_id, o.district_id, b.district_id, f.district_id) as district_id,
			       coalesce(d.contact_phone, o.contact_phone, b.contact_phone, f.contact_phone) as contact_phone
			from verification_requests v
			join roles r on r.id = v.role_id
			join users u on u.id = v.user_id
			left join farmer_profiles f on r.code = 'FARMER' and f.user_id = v.user_id
			left join buyer_profiles b on r.code = 'BUYER' and b.user_id = v.user_id
			left join dealer_profiles d on r.code = 'DEALER' and d.user_id = v.user_id
			left join officer_profiles o on r.code = 'OFFICER' and o.user_id = v.user_id
			""";

	private static final String HAS_PHONE = "select contact_phone is not null from (" + DETAILS + ") where id = :id";

	private static final String OPEN = DETAILS + """
			where v.status = 'PENDING' and r.code in (:roles)
			order by v.id
			limit :limit offset :offset
			""";

	private static final String APPROVED = DETAILS + """
			where v.status = 'APPROVED' and r.code in (:roles)
			order by v.decided_at desc, v.id desc
			limit :limit offset :offset
			""";

	private static final String COUNT_APPROVED = """
			select count(*) from verification_requests v join roles r on r.id = v.role_id
			where v.status = 'APPROVED' and r.code in (:roles)
			""";

	private static final String APPROVED_AMONG = """
			select v.user_id from verification_requests v join roles r on r.id = v.role_id
			where v.status = 'APPROVED' and r.code = :role and v.user_id in (:userIds)
			""";

	private static final String APPROVED_DEALERS = """
			select d.user_id, d.business_name, d.district_id
			from dealer_profiles d
			    join users u on u.id = d.user_id and u.status = 'ACTIVE'
			    join verification_requests v on v.user_id = d.user_id and v.status = 'APPROVED'
			    join roles r on r.id = v.role_id and r.code = 'DEALER'
			where d.user_id in (:userIds)
			""";

	private static final String REMOVE = """
			update verification_requests
			set status = 'REMOVED', reason = :reason, decided_at = now(), decided_by = :removedBy
			where id = :id and status = 'APPROVED'
			""";

	private static final String COUNT_OPEN = """
			select count(*) from verification_requests v join roles r on r.id = v.role_id
			where v.status = 'PENDING' and r.code in (:roles)
			""";

	private final JdbcClient jdbc;

	VerificationQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The newest request, which is the state now; empty when the user never asked. */
	public Optional<RequestRow> latest(long userId, Role... roles) {
		return this.jdbc.sql(LATEST)
			.param("userId", userId)
			.param("roles", List.of(roles).stream().map(Role::name).toList())
			.query(VerificationQueries::toRequest)
			.optional();
	}

	public Optional<RequestRow> find(long requestId) {
		return this.jdbc.sql(FIND).param("id", requestId).query(VerificationQueries::toRequest).optional();
	}

	/** Whether the user saved a phone number that an administrator can call. */
	public boolean hasPhone(long requestId) {
		return this.jdbc.sql(HAS_PHONE).param("id", requestId).query(Boolean.class).single();
	}

	/**
	 * @return the new ID, or empty when the user already has an open or approved request
	 */
	public Optional<Long> insert(long userId, Role role) {
		return this.jdbc.sql(INSERT).param("userId", userId).param("roleId", role.id()).query(Long.class).optional();
	}

	/**
	 * Takes back an open request, because the details changed. The new details get a new
	 * request, so an administrator never approves something they did not see.
	 * @return whether there was one
	 */
	public boolean deleteOpen(long userId, Role role) {
		return this.jdbc.sql(DELETE_OPEN).param("userId", userId).param("roleId", role.id()).update() > 0;
	}

	/**
	 * The user is not verified in this role any more.
	 * @param removedBy the administrator who took it back, or null when the user caused
	 * it
	 * @return the request that was approved, or empty when there was none
	 */
	public Optional<Long> removeApproval(long userId, Role role, Long removedBy) {
		return this.jdbc.sql(REMOVE_APPROVAL)
			.param("userId", userId)
			.param("roleId", role.id())
			.param("removedBy", removedBy, Types.BIGINT)
			.query(Long.class)
			.optional();
	}

	/**
	 * @param reason why it was refused, or null
	 * @return {@code false} when it was decided already
	 */
	public boolean decide(long requestId, VerificationStatus status, String reason, long decidedBy) {
		return this.jdbc.sql(DECIDE)
			.param("id", requestId)
			.param("status", status.name())
			.param("reason", reason, Types.VARCHAR)
			.param("decidedBy", decidedBy)
			.update() > 0;
	}

	public void addFile(long requestId, long fileId) {
		this.jdbc.sql(ADD_FILE).param("requestId", requestId).param("fileId", fileId).update();
	}

	public List<Long> files(long requestId) {
		return this.jdbc.sql(FILES).param("requestId", requestId).query(Long.class).list();
	}

	/** Open requests with the details of the user, the longest waiting first. */
	public List<VerificationRequest> open(Collection<String> roles, int limit, long offset) {
		return details(OPEN, roles, limit, offset);
	}

	/** Approved requests with the details of the user, the newest decision first. */
	public List<VerificationRequest> approved(Collection<String> roles, int limit, long offset) {
		return details(APPROVED, roles, limit, offset);
	}

	public long countApproved(Collection<String> roles) {
		return this.jdbc.sql(COUNT_APPROVED).param("roles", roles).query(Long.class).single();
	}

	public Map<Long, ApprovedDealer> approvedDealers(Collection<Long> userIds) {
		Map<Long, ApprovedDealer> dealers = new HashMap<>();
		this.jdbc.sql(APPROVED_DEALERS).param("userIds", userIds).query((row) -> {
			dealers.put(row.getLong("user_id"),
					new ApprovedDealer(row.getString("business_name"), row.getShort("district_id")));
		});
		return dealers;
	}

	public Set<Long> approvedAmong(Collection<Long> userIds, String role) {
		return this.jdbc.sql(APPROVED_AMONG).param("userIds", userIds).param("role", role).query(Long.class).set();
	}

	/**
	 * @return {@code false} when the request is not approved
	 */
	public boolean remove(long requestId, String reason, long removedBy) {
		return this.jdbc.sql(REMOVE)
			.param("id", requestId)
			.param("reason", reason)
			.param("removedBy", removedBy)
			.update() > 0;
	}

	private List<VerificationRequest> details(String sql, Collection<String> roles, int limit, long offset) {
		return this.jdbc.sql(sql)
			.param("roles", roles)
			.param("limit", limit)
			.param("offset", offset)
			.query((row, number) -> new VerificationRequest(row.getLong("id"), row.getLong("user_id"),
					row.getString("code"), row.getString("full_name"), row.getString("email"),
					instant(row, "requested_at"), row.getString("business_name"), row.getString("registration_number"),
					row.getString("officer_number"), row.getInt("district_id"), row.getString("service_area"),
					row.getString("village"), row.getObject("farming_since", Integer.class),
					row.getString("contact_phone"), files(row.getLong("id"))))
			.list();
	}

	public long countOpen(Collection<String> roles) {
		return this.jdbc.sql(COUNT_OPEN).param("roles", roles).query(Long.class).single();
	}

	private static RequestRow toRequest(ResultSet row, int number) throws SQLException {
		return new RequestRow(row.getLong("id"), row.getLong("user_id"), Role.valueOf(row.getString("code")),
				VerificationStatus.valueOf(row.getString("status")), row.getString("reason"),
				instant(row, "requested_at"));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		return row.getObject(column, OffsetDateTime.class).toInstant();
	}

	/** One verification request; {@code reason} is null when there is none. */
	public record RequestRow(long id, long userId, Role role, VerificationStatus status, String reason,
			Instant requestedAt) {

	}

}
