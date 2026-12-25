package lk.agritech.connect.accounts.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import lk.agritech.connect.accounts.internal.repository.SessionQueries;
import lk.agritech.connect.accounts.internal.repository.SessionQueries.SessionRow;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.accounts.internal.web.dto.SignedInResponse;
import lk.agritech.connect.accounts.internal.web.dto.UserResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.security.AccessToken;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Signed-in sessions (ATC-002). A session is a chain of refresh tokens: each one can be
 * used once, and using it gives the next one together with a new access token.
 * <p>
 * Every change first locks the user, so ending all sessions cannot miss a token that is
 * being replaced in the same moment.
 */
@Service
@EnableConfigurationProperties(SessionProperties.class)
public class SessionService {

	/**
	 * Two open tabs can send the same token at almost the same time. Within this time the
	 * second one also gets a new token; later, a used token counts as stolen.
	 */
	static final Duration REPLACED_GRACE = Duration.ofSeconds(10);

	static final String SESSION_OVER = "Your session has ended. Sign in again.";

	private static final Logger log = LoggerFactory.getLogger(SessionService.class);

	private final SessionQueries sessions;

	private final UserQueries users;

	private final AccessTokenIssuer accessTokens;

	private final SessionProperties properties;

	private final Clock clock;

	@Autowired
	SessionService(SessionQueries sessions, UserQueries users, AccessTokenIssuer accessTokens,
			SessionProperties properties) {
		this(sessions, users, accessTokens, properties, Clock.systemUTC());
	}

	SessionService(SessionQueries sessions, UserQueries users, AccessTokenIssuer accessTokens,
			SessionProperties properties, Clock clock) {
		this.sessions = sessions;
		this.users = users;
		this.accessTokens = accessTokens;
		this.properties = properties;
		this.clock = clock;
	}

	/** Starts a session for a user whose password was just checked. */
	@Transactional
	public SignedIn start(UserRow user) {
		Instant now = this.clock.instant();
		this.users.lock(user.id());
		this.sessions.deleteExpired(user.id(), now);
		this.users.setLastLogin(user.id(), now);
		return issue(user, UUID.randomUUID(), now, now.plus(this.properties.maxLifetime()));
	}

	/**
	 * Swaps a refresh token for the next one and a new access token. The roles are read
	 * again, so a role change reaches the website here at the latest.
	 * @throws ApiException 401 when the token is unknown, expired, ended or already used.
	 * What was ended before throwing stays ended ({@code noRollbackFor}).
	 */
	@Transactional(noRollbackFor = ApiException.class)
	public SignedIn refresh(String token) {
		Instant now = this.clock.instant();
		SessionRow session = findLocked(token);
		if (session == null || session.endedAt() != null || !session.expiresAt().isAfter(now)) {
			throw sessionOver();
		}
		if (session.replacedAt() != null && session.replacedAt().plus(REPLACED_GRACE).isBefore(now)) {
			log.warn("A used refresh token came back; all sessions of user {} are ended", session.userId());
			this.sessions.endAll(session.userId(), now);
			throw sessionOver();
		}
		UserRow user = this.users.findById(session.userId()).orElseThrow(SessionService::sessionOver);
		if (!user.active()) {
			this.sessions.endAll(user.id(), now);
			throw sessionOver();
		}
		this.sessions.markReplaced(session.id(), now);
		this.sessions.deleteExpired(user.id(), now);
		return issue(user, session.familyId(), now, session.familyExpiresAt());
	}

	/** Signs out on this device. An unknown token is fine: there is nothing to end. */
	@Transactional
	public void end(String token) {
		SessionRow session = findLocked(token);
		if (session != null) {
			this.sessions.endFamily(session.familyId(), this.clock.instant());
		}
	}

	/**
	 * The token's row, read again after the user is locked, or {@code null}.
	 */
	private SessionRow findLocked(String token) {
		String hash = RefreshToken.hash(token);
		SessionRow found = this.sessions.find(hash).orElse(null);
		if (found == null) {
			return null;
		}
		this.users.lock(found.userId());
		return this.sessions.find(hash).orElse(null);
	}

	private SignedIn issue(UserRow user, UUID familyId, Instant now, Instant familyExpiresAt) {
		Instant idleEnd = now.plus(this.properties.idleTimeout());
		RefreshToken next = RefreshToken.create(idleEnd.isBefore(familyExpiresAt) ? idleEnd : familyExpiresAt);
		this.sessions.insert(user.id(), familyId, RefreshToken.hash(next.value()), now, next.expiresAt(),
				familyExpiresAt);
		List<String> roles = this.users.roles(user.id());
		AccessToken access = this.accessTokens.issue(user.id(), new LinkedHashSet<>(roles));
		return new SignedIn(new SignedInResponse(access.value(), access.expiresAt(), UserResponse.of(user, roles)),
				next);
	}

	private static ApiException sessionOver() {
		return new ApiException(ErrorCode.UNAUTHORIZED, SESSION_OVER);
	}

	/**
	 * What a sign-in or refresh gives.
	 *
	 * @param response the answer for the website
	 * @param refreshToken only for the HttpOnly cookie, never in the answer
	 */
	public record SignedIn(SignedInResponse response, RefreshToken refreshToken) {

	}

}
