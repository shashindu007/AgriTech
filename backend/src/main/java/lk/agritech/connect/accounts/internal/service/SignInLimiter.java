package lk.agritech.connect.accounts.internal.service;

import java.time.Duration;

import lk.agritech.connect.shared.limit.Limit;
import lk.agritech.connect.shared.limit.RateLimiter;

import org.springframework.stereotype.Component;

/**
 * Limits how often someone can try to sign in (ATC-002), so a password cannot be guessed
 * by trying many. Two limits count for every attempt:
 * <ul>
 * <li>the same account from the same place: 5 attempts, then one more every 3
 * minutes;</li>
 * <li>the same account from anywhere: 30 attempts, then one more every 2 minutes. It is
 * wider, so a stranger cannot easily lock the owner out, and it still holds when someone
 * pretends to be in many places.</li>
 * </ul>
 * A third limit, for one place and all accounts, is in {@code RequestLimitFilter}.
 */
@Component
public class SignInLimiter {

	static final int PER_PLACE = 5;

	static final int PER_ACCOUNT = 30;

	private static final Limit PLACE_LIMIT = new Limit(PER_PLACE, Duration.ofMinutes(15));

	private static final Limit ACCOUNT_LIMIT = new Limit(PER_ACCOUNT, Duration.ofHours(1));

	private static final String AT_PLACE = "sign-in-account-at-place";

	private static final String ANYWHERE = "sign-in-account";

	private final RateLimiter limiter;

	SignInLimiter(RateLimiter limiter) {
		this.limiter = limiter;
	}

	/**
	 * Counts one attempt.
	 * @param email the normalized email address
	 * @param place where the request comes from, as far as we know
	 * @return {@code false} when there were too many attempts
	 */
	public boolean tryAttempt(String email, String place) {
		return this.limiter.count(AT_PLACE, at(email, place), PLACE_LIMIT).isZero()
				&& this.limiter.count(ANYWHERE, email, ACCOUNT_LIMIT).isZero();
	}

	/** The right password was given: earlier typing mistakes no longer count. */
	public void reset(String email, String place) {
		this.limiter.forget(AT_PLACE, at(email, place));
		this.limiter.forget(ANYWHERE, email);
	}

	private static String at(String email, String place) {
		return email + "\n" + place;
	}

}
