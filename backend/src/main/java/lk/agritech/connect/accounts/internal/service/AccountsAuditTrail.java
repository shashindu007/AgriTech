package lk.agritech.connect.accounts.internal.service;

import java.util.Map;
import java.util.Set;

import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.domain.VerificationStatus;
import lk.agritech.connect.accounts.internal.repository.VerificationQueries.RequestRow;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.stereotype.Component;

/**
 * The one place where the accounts module records changes for the audit history
 * (ATC-097): roles and verification. Each method is called inside the transaction that
 * saves the change.
 */
@Component
class AccountsAuditTrail {

	/** Audit action names. Never rename them: old rows keep the old name. */
	static final String ROLES_CHANGED = "USER_ROLES_CHANGED";

	static final String VERIFICATION_APPROVED = "VERIFICATION_APPROVED";

	static final String VERIFICATION_REJECTED = "VERIFICATION_REJECTED";

	static final String VERIFICATION_REMOVED = "VERIFICATION_REMOVED";

	private static final String REQUESTS = "verification_requests";

	private final AuditLog audit;

	AccountsAuditTrail(AuditLog audit) {
		this.audit = audit;
	}

	void rolesChanged(long userId, Set<Role> before, Set<Role> after, long actorId) {
		this.audit.record(new AuditEntry(actorId, ROLES_CHANGED, "users", userId, null, Map.of("roles", before),
				Map.of("roles", after)));
	}

	void verificationDecided(RequestRow request, VerificationStatus status, String reason, long actorId) {
		String action = (status == VerificationStatus.APPROVED) ? VERIFICATION_APPROVED : VERIFICATION_REJECTED;
		this.audit.record(new AuditEntry(actorId, action, REQUESTS, request.id(), reason,
				state(request.userId(), request.role(), request.status()),
				state(request.userId(), request.role(), status)));
	}

	/**
	 * @param actorId the administrator, or the user when a verified name was changed
	 */
	void verificationRemoved(long requestId, long userId, Role role, long actorId) {
		verificationRemoved(requestId, userId, role, actorId, null);
	}

	void verificationRemoved(long requestId, long userId, Role role, long actorId, String reason) {
		this.audit.record(new AuditEntry(actorId, VERIFICATION_REMOVED, REQUESTS, requestId, reason,
				state(userId, role, VerificationStatus.APPROVED), state(userId, role, VerificationStatus.REMOVED)));
	}

	private static Map<String, Object> state(long userId, Role role, VerificationStatus status) {
		return Map.of("userId", userId, "role", role, "status", status);
	}

}
