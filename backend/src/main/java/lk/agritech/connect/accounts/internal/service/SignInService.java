package lk.agritech.connect.accounts.internal.service;

import java.util.UUID;

import lk.agritech.connect.accounts.internal.domain.EmailAddress;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.accounts.internal.service.SessionService.SignedIn;
import lk.agritech.connect.accounts.internal.web.dto.SignInRequest;
import lk.agritech.connect.accounts.internal.web.dto.UserResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks an email address and password (ATC-002).
 * <p>
 * An unknown email and a wrong password get the same answer after about the same time, so
 * nobody can find out who has an account. Only someone who knows the password hears that
 * the account is suspended (ATC-092).
 */
@Service
public class SignInService {

	static final String WRONG_DETAILS = "The email address or password is wrong.";

	static final String TOO_MANY = "Too many attempts. Wait a few minutes and try again.";

	static final String SUSPENDED = "This account is suspended. The reason is in the email we sent you.";

	private final UserQueries users;

	private final PasswordEncoder passwordEncoder;

	private final SignInLimiter limiter;

	private final SessionService sessions;

	/** Checked when no account has the email, so that answer is not faster. */
	private final String unknownUserHash;

	SignInService(UserQueries users, PasswordEncoder passwordEncoder, SignInLimiter limiter, SessionService sessions) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.limiter = limiter;
		this.sessions = sessions;
		this.unknownUserHash = passwordEncoder.encode(UUID.randomUUID().toString());
	}

	/**
	 * Not one transaction: checking a password is slow on purpose and must not hold a
	 * database connection.
	 * @param place where the request comes from, only used to limit attempts
	 * @throws ApiException 401 for wrong details, 403 ACCOUNT_SUSPENDED, 429 after too
	 * many attempts
	 */
	public SignedIn signIn(SignInRequest request, String place) {
		String email = EmailAddress.normalize(request.email());
		if (!this.limiter.tryAttempt(email, place)) {
			throw new ApiException(ErrorCode.TOO_MANY_REQUESTS, TOO_MANY);
		}
		UserRow user = this.users.findByEmail(email).orElse(null);
		boolean passwordIsRight = this.passwordEncoder.matches(request.password(),
				(user != null) ? user.passwordHash() : this.unknownUserHash);
		if (user == null || !passwordIsRight) {
			throw new ApiException(ErrorCode.UNAUTHORIZED, WRONG_DETAILS);
		}
		if (!user.active()) {
			throw new ApiException(ErrorCode.ACCOUNT_SUSPENDED, SUSPENDED);
		}
		this.limiter.reset(email, place);
		return this.sessions.start(user);
	}

	/** The signed-in user, with the roles as they are now. */
	@Transactional(readOnly = true)
	public UserResponse currentUser(long userId) {
		return this.users.findById(userId)
			.filter(UserRow::active)
			.map((user) -> UserResponse.of(user, this.users.roles(userId)))
			.orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, SessionService.SESSION_OVER));
	}

}
