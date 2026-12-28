package lk.agritech.connect.accounts.internal.service;

import java.util.List;
import java.util.stream.Stream;

import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.VerificationQueries;
import lk.agritech.connect.accounts.internal.web.dto.VerificationResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;

import org.springframework.stereotype.Service;

/**
 * What farmers and buyers can do about their own verification (ATC-091): see it, ask for
 * it, and lose it when something an administrator checked changes. The profile services
 * call it inside their own transaction, after they locked the user.
 */
@Service
class ProfileVerificationService {

	static final String ALREADY_ASKED = "You already asked to be verified.";

	static final String PHONE_NEEDED = "Add your phone number first. An administrator contacts you on it.";

	static final String NAME_LOCKED = "An administrator approved your dealer or officer account with this name, "
			+ "so it cannot be changed here.";

	private final VerificationQueries verifications;

	private final UserQueries users;

	private final AccountsAuditTrail audit;

	ProfileVerificationService(VerificationQueries verifications, UserQueries users, AccountsAuditTrail audit) {
		this.verifications = verifications;
		this.users = users;
		this.audit = audit;
	}

	VerificationResponse status(long userId, Role role) {
		return this.verifications.latest(userId, role)
			.map((request) -> new VerificationResponse(request.status(), request.reason(), request.requestedAt()))
			.orElse(VerificationResponse.NONE);
	}

	/**
	 * Asks an administrator to verify the user.
	 * @param phone the saved number of this profile, or null
	 * @throws InvalidInputException when there is no phone number to check (400)
	 * @throws ConflictException when a request is open or approved already (409)
	 */
	void ask(long userId, Role role, String phone) {
		if (phone == null) {
			throw new InvalidInputException(List.of(new InvalidField("profile.phone", PHONE_NEEDED)));
		}
		this.verifications.insert(userId, role).orElseThrow(() -> new ConflictException(ALREADY_ASKED));
	}

	/**
	 * Saves the name of the person. A new name takes the farmer badge and the buyer badge
	 * away, because the name belongs to the account and not to one profile.
	 * @return whether the name is a new one
	 * @throws ConflictException when a dealer or officer was approved with the old name
	 * (409)
	 */
	boolean rename(long userId, String fullName) {
		boolean sameName = this.users.findById(userId).filter((user) -> user.fullName().equals(fullName)).isPresent();
		if (sameName) {
			return false;
		}
		if (Stream.of(Role.values()).anyMatch((role) -> !role.isBadgeOnly() && isVerified(userId, role))) {
			throw new ConflictException(NAME_LOCKED);
		}
		this.users.setFullName(userId, fullName);
		Stream.of(Role.values()).filter(Role::isBadgeOnly).forEach((role) -> checkedDetailsChanged(userId, role));
		return true;
	}

	/**
	 * Something an administrator checked, or is about to check, has changed: an approval
	 * is taken back and an open request is made new.
	 */
	void checkedDetailsChanged(long userId, Role role) {
		this.verifications.removeApproval(userId, role, null)
			.ifPresent((requestId) -> this.audit.verificationRemoved(requestId, userId, role, userId));
		// An administrator must see the new details before deciding
		if (this.verifications.deleteOpen(userId, role)) {
			this.verifications.insert(userId, role);
		}
	}

	private boolean isVerified(long userId, Role role) {
		return !this.verifications.approvedAmong(List.of(userId), role.name()).isEmpty();
	}

}
