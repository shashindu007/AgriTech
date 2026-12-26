package lk.agritech.connect.accounts.internal.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.accounts.SharedContact;
import lk.agritech.connect.accounts.VerificationRequest;
import lk.agritech.connect.accounts.events.VerificationDecided;
import lk.agritech.connect.accounts.internal.domain.VerificationStatus;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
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

	private static final int MAX_REASON = 500;

	private final VerificationQueries verifications;

	private final UserQueries users;

	private final AccountsAuditTrail audit;

	private final ApplicationEventPublisher events;

	private final PrivacyService privacy;

	VerificationService(VerificationQueries verifications, UserQueries users, AccountsAuditTrail audit,
			ApplicationEventPublisher events, PrivacyService privacy) {
		this.verifications = verifications;
		this.users = users;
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
	public List<VerificationRequest> findOpenVerifications(Collection<String> roles, int limit, long offset) {
		return roles.isEmpty() ? List.of() : this.verifications.open(roles, limit, offset);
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
		String text = (reason != null) ? reason.strip() : "";
		if (text.isEmpty() || text.length() > MAX_REASON) {
			throw new InvalidInputException(
					List.of(new InvalidField("reason", "Write a reason of at most 500 characters.")));
		}
		decide(requestId, VerificationStatus.REJECTED, text, adminId);
	}

	private RequestRow decide(long requestId, VerificationStatus status, String reason, long adminId) {
		RequestRow request = this.verifications.find(requestId).orElseThrow(VerificationService::notFound);
		// Waits when the user is changing the details now; that takes this request away
		this.users.lock(request.userId());
		if (this.verifications.find(requestId).isEmpty()) {
			throw notFound();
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
