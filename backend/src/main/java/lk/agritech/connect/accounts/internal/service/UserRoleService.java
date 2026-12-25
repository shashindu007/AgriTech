package lk.agritech.connect.accounts.internal.service;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.repository.SessionQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.VerificationQueries;
import lk.agritech.connect.accounts.internal.web.dto.UserRolesResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An administrator changes the roles of a user (ATC-009). Besides this, only the approval
 * of a dealer or officer ({@link VerificationService}) gives a role to an existing
 * account.
 */
@Service
public class UserRoleService {

	static final String LAST_ADMIN = "This is the only administrator. Make someone else an administrator first.";

	private final UserQueries users;

	private final SessionQueries sessions;

	private final VerificationQueries verifications;

	private final AccountsAuditTrail audit;

	UserRoleService(UserQueries users, SessionQueries sessions, VerificationQueries verifications,
			AccountsAuditTrail audit) {
		this.users = users;
		this.sessions = sessions;
		this.verifications = verifications;
		this.audit = audit;
	}

	/**
	 * Saves the new roles and ends the user's sessions, so the user signs in again with
	 * the new roles. An access token that was already given keeps the old roles until it
	 * expires, at most 15 minutes later.
	 * @param adminId the administrator who makes the change
	 * @throws NotFoundException when there is no such user (404)
	 * @throws ConflictException when nobody would be an administrator any more (409)
	 */
	@Transactional
	public UserRolesResponse changeRoles(long adminId, long userId, Set<Role> newRoles) {
		this.users.lockAdminRole();
		this.users.lock(userId);
		if (this.users.findById(userId).isEmpty()) {
			throw new NotFoundException("This user does not exist.");
		}
		Set<Role> oldRoles = EnumSet.noneOf(Role.class);
		this.users.roles(userId).forEach((role) -> oldRoles.add(Role.valueOf(role)));
		if (oldRoles.equals(newRoles)) {
			return response(userId);
		}
		if (oldRoles.contains(Role.ADMIN) && !newRoles.contains(Role.ADMIN) && !this.users.otherAdminExists(userId)) {
			throw new ConflictException(LAST_ADMIN);
		}

		for (Role role : Role.values()) {
			if (newRoles.contains(role) && !oldRoles.contains(role)) {
				this.users.grantRole(userId, role, adminId);
			}
			else if (oldRoles.contains(role) && !newRoles.contains(role)) {
				this.users.removeRole(userId, role);
				// Otherwise a dealer would look approved but have no tools, and could not
				// ask again
				this.verifications.removeApproval(userId, role, adminId)
					.ifPresent((requestId) -> this.audit.verificationRemoved(requestId, userId, role, adminId));
			}
		}
		this.sessions.endAll(userId, Instant.now());
		this.audit.rolesChanged(userId, oldRoles, newRoles, adminId);
		return response(userId);
	}

	private UserRolesResponse response(long userId) {
		return new UserRolesResponse(userId, List.copyOf(this.users.roles(userId)));
	}

}
