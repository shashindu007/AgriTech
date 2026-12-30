package lk.agritech.connect.accounts.internal.service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.accounts.ApprovedDealer;
import lk.agritech.connect.accounts.EmailRecipient;
import lk.agritech.connect.accounts.SharedContact;
import lk.agritech.connect.accounts.VerificationRequest;
import lk.agritech.connect.accounts.events.VerificationDecided;
import lk.agritech.connect.accounts.events.VerificationRemoved;
import lk.agritech.connect.accounts.internal.domain.VerificationStatus;
import lk.agritech.connect.accounts.internal.repository.SessionQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.accounts.internal.repository.VerificationQueries;
import lk.agritech.connect.accounts.internal.repository.VerificationQueries.RequestRow;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrators decide verification requests (ATC-008). The screens are in the admin
 * module (ATC-090, ATC-091). The contact a user shares (ATC-006) comes from
 * {@link PrivacyService}.
 */
@Service
class VerificationService implements AccountsApi {

	static final String DECIDED = "This request was decided already.";

	static final String OWN_REQUEST = "This is your own request. Another administrator has to decide it.";

	static final String NO_PHONE = "There is no phone number to check, so this request cannot be approved.";

	static final String NOT_APPROVED = "This request is not approved, so there is nothing to remove.";

	private static final int MAX_REASON = 500;

	private final VerificationQueries verifications;

	private final UserQueries users;

	private final SessionQueries sessions;

	private final AccountsAuditTrail audit;

	private final ApplicationEventPublisher events;

	private final PrivacyService privacy;

	VerificationService(VerificationQueries verifications, UserQueries users, SessionQueries sessions,
			AccountsAuditTrail audit, ApplicationEventPublisher events, PrivacyService privacy) {
		this.verifications = verifications;
		this.users = users;
		this.sessions = sessions;
		this.audit = audit;
		this.events = events;
		this.privacy = privacy;
	}

	@Override
	public SharedContact findSharedContact(long userId) {
		return this.privacy.sharedContact(userId);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<ApprovedDealer> findApprovedDealer(long userId) {
		return Optional.ofNullable(findApprovedDealers(Set.of(userId)).get(userId));
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, ApprovedDealer> findApprovedDealers(Collection<Long> userIds) {
		return userIds.isEmpty() ? Map.of() : this.verifications.approvedDealers(userIds);
	}

	@Override
	@Transactional(readOnly = true)
	public List<VerificationRequest> findOpenVerifications(Collection<String> roles, int limit, long offset) {
		return roles.isEmpty() ? List.of() : this.verifications.open(roles, limit, offset);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<EmailRecipient> findEmailRecipient(long userId) {
		return this.users.findById(userId)
			.filter((user) -> user.active() && user.email() != null)
			.map((user) -> new EmailRecipient(user.email(), user.preferredLanguage()));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<String> findNewsLanguage(long userId) {
		return this.users.findById(userId).filter(UserRow::active).map(UserRow::preferredLanguage);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, String> findNames(Collection<Long> userIds) {
		return userIds.isEmpty() ? Map.of() : this.users.names(userIds);
	}

	@Override
	@Transactional(readOnly = true)
	public long countOpenVerifications(Collection<String> roles) {
		return roles.isEmpty() ? 0 : this.verifications.countOpen(roles);
	}

	@Override
	@Transactional
	public void approveVerification(long requestId, long adminId) {
		RequestRow request = decide(requestId, VerificationStatus.APPROVED, null, adminId);
		// The next refresh of the user's access token has the new role; no session ends
		this.users.grantRole(request.userId(), request.role(), adminId);
	}

	@Override
	@Transactional
	public void rejectVerification(long requestId, long adminId, String reason) {
		decide(requestId, VerificationStatus.REJECTED, checkReason(reason), adminId);
	}

	@Override
	@Transactional(readOnly = true)
	public List<VerificationRequest> findApprovedVerifications(Collection<String> roles, int limit, long offset) {
		return roles.isEmpty() ? List.of() : this.verifications.approved(roles, limit, offset);
	}

	@Override
	@Transactional(readOnly = true)
	public long countApprovedVerifications(Collection<String> roles) {
		return roles.isEmpty() ? 0 : this.verifications.countApproved(roles);
	}

	@Override
	@Transactional(readOnly = true)
	public Set<Long> findVerified(Collection<Long> userIds, String role) {
		return userIds.isEmpty() ? Set.of() : this.verifications.approvedAmong(userIds, role);
	}

	@Override
	@Transactional
	public void removeVerification(long requestId, long adminId, String reason) {
		String text = checkReason(reason);
		RequestRow request = this.verifications.find(requestId).orElseThrow(VerificationService::notFound);
		// The user may be changing the verified name now; that takes the badge away too
		this.users.lock(request.userId());
		if (!this.verifications.remove(requestId, text, adminId)) {
			throw new ConflictException(NOT_APPROVED);
		}
		if (!request.role().isBadgeOnly()) {
			this.users.removeRole(request.userId(), request.role());
			this.sessions.endAll(request.userId(), Instant.now());
		}
		this.audit.verificationRemoved(requestId, request.userId(), request.role(), adminId, text);
		this.events.publishEvent(new VerificationRemoved(requestId, request.userId(), request.role().name(), text));
	}

	private static String checkReason(String reason) {
		String text = (reason != null) ? reason.strip() : "";
		if (text.isEmpty() || text.length() > MAX_REASON) {
			throw new InvalidInputException(
					List.of(new InvalidField("reason", "Write a reason of at most 500 characters.")));
		}
		return text;
	}

	private RequestRow decide(long requestId, VerificationStatus status, String reason, long adminId) {
		RequestRow request = this.verifications.find(requestId).orElseThrow(VerificationService::notFound);
		if (request.userId() == adminId) {
			throw new ConflictException(OWN_REQUEST);
		}
		// Waits when the user is changing the details now; that takes this request away
		this.users.lock(request.userId());
		if (this.verifications.find(requestId).isEmpty()) {
			throw notFound();
		}
		// Dealers and officers are checked with their documents, the others only by phone
		if (status == VerificationStatus.APPROVED && request.role().isBadgeOnly()
				&& !this.verifications.hasPhone(requestId)) {
			throw new ConflictException(NO_PHONE);
		}
		if (!this.verifications.decide(requestId, status, reason, adminId)) {
			throw new ConflictException(DECIDED);
		}
		this.audit.verificationDecided(request, status, reason, adminId);
		this.events.publishEvent(new VerificationDecided(requestId, request.userId(), request.role().name(),
				status == VerificationStatus.APPROVED, reason));
		return request;
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Verification request");
	}

}
