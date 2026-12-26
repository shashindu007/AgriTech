package lk.agritech.connect.accounts;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Suspending accounts, for the administrator screens (ATC-092). Like the verification
 * methods of {@link AccountsApi} these <strong>do not check who is asking</strong>, so
 * the endpoint that calls them must be for administrators only.
 */
public interface AccountModerationApi {

	/** These accounts by ID. An ID without an account is left out. */
	Map<Long, UserAccount> findAccounts(Collection<Long> userIds);

	/** The suspended accounts, the newest first. */
	List<UserAccount> findSuspended(int limit, long offset);

	long countSuspended();

	/**
	 * Suspends an account: the user is signed out everywhere at once and cannot sign in,
	 * and gets an email with the reason. {@code UserSuspended} is published inside the
	 * same transaction.
	 * @param reason 1 to 500 characters, the user reads it
	 * @throws lk.agritech.connect.shared.error.NotFoundException when there is no such
	 * account (404)
	 * @throws lk.agritech.connect.shared.error.ConflictException when it is the
	 * administrator's own account, another administrator, or not active (409)
	 */
	void suspend(long userId, long adminId, String reason);

	/**
	 * Lets a suspended user sign in again and tells them by email.
	 * @param reason 1 to 500 characters, for the audit history
	 * @throws lk.agritech.connect.shared.error.ConflictException when the account is not
	 * suspended (409)
	 */
	void liftSuspension(long userId, long adminId, String reason);

}
