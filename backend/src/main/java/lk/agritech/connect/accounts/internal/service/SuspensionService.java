package lk.agritech.connect.accounts.internal.service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.accounts.AccountModerationApi;
import lk.agritech.connect.accounts.UserAccount;
import lk.agritech.connect.accounts.events.SuspensionLifted;
import lk.agritech.connect.accounts.events.UserSuspended;
import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.repository.SessionQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.security.BlockedAccounts;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Suspends accounts and opens them again (ATC-092). */
@Service
class SuspensionService implements AccountModerationApi, BlockedAccounts {

	static final String OWN_ACCOUNT = "This is your own account, so you cannot suspend it.";

	static final String ADMINISTRATOR = "This user is an administrator. Take that role away first.";

	static final String NOT_ACTIVE = "This account is suspended already.";

	static final String NOT_SUSPENDED = "This account is not suspended.";

	private final UserQueries users;

	private final SessionQueries sessions;

	private final AccountsAuditTrail audit;

	private final ApplicationEventPublisher events;

	SuspensionService(UserQueries users, SessionQueries sessions, AccountsAuditTrail audit,
			ApplicationEventPublisher events) {
		this.users = users;
		this.sessions = sessions;
		this.audit = audit;
		this.events = events;
	}

	@Override
	public boolean isBlocked(long userId) {
		return this.users.isBlocked(userId);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, UserAccount> findAccounts(Collection<Long> userIds) {
		if (userIds.isEmpty()) {
			return Map.of();
		}
		return this.users.findAll(userIds)
			.stream()
			.map(this::toAccount)
			.collect(Collectors.toMap(UserAccount::id, Function.identity()));
	}

	@Override
	@Transactional(readOnly = true)
	public List<UserAccount> findSuspended(int limit, long offset) {
		List<Long> ids = this.users.findSuspended(limit, offset);
		Map<Long, UserAccount> accounts = findAccounts(ids);
		return ids.stream().map(accounts::get).filter(Objects::nonNull).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public long countSuspended() {
		return this.users.countSuspended();
	}

	@Override
	@Transactional
	public void suspend(long userId, long adminId, String reason) {
		if (userId == adminId) {
			throw new ConflictException(OWN_ACCOUNT);
		}
		lock(userId);
		if (this.users.roles(userId).contains(Role.ADMIN.name())) {
			throw new ConflictException(ADMINISTRATOR);
		}
		if (!this.users.suspend(userId)) {
			throw new ConflictException(NOT_ACTIVE);
		}
		this.sessions.endAll(userId, Instant.now());
		this.audit.suspended(userId, adminId, reason);
		this.events.publishEvent(new UserSuspended(userId, reason));
	}

	@Override
	@Transactional
	public void liftSuspension(long userId, long adminId, String reason) {
		lock(userId);
		if (!this.users.liftSuspension(userId)) {
			throw new ConflictException(NOT_SUSPENDED);
		}
		this.audit.suspensionLifted(userId, adminId, reason);
		this.events.publishEvent(new SuspensionLifted(userId));
	}

	/** A sign-in or a change of roles at the same moment is finished first. */
	private void lock(long userId) {
		this.users.lock(userId);
		if (this.users.findById(userId).isEmpty()) {
			throw new NotFoundException("User");
		}
	}

	private UserAccount toAccount(UserRow user) {
		return new UserAccount(user.id(), user.fullName(), user.email(), this.users.roles(user.id()), !user.active());
	}

}
