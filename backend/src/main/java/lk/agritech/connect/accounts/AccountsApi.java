package lk.agritech.connect.accounts;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What other modules may ask the accounts module. The verification methods are for the
 * administrator screens (ATC-090, ATC-091): <strong>they do not check who is
 * asking</strong>, so the endpoint that calls them must be for administrators only.
 */
public interface AccountsApi {

	/**
	 * The open requests, the longest waiting first.
	 * @param roles role names, for example {@code DEALER} and {@code OFFICER}
	 */
	List<VerificationRequest> findOpenVerifications(Collection<String> roles, int limit, long offset);

	/** How many requests {@link #findOpenVerifications} has in total. */
	long countOpenVerifications(Collection<String> roles);

	/**
	 * The names of these users, for an administrator screen such as the audit history
	 * (ATC-097). Never show them to other users. An ID without an account is left out.
	 */
	Map<Long, String> findNames(Collection<Long> userIds);

	/**
	 * Approves a request and gives the role, so the tools of that role open. The user
	 * does not have to sign in again.
	 * @param adminId the administrator who decides
	 * @throws lk.agritech.connect.shared.error.NotFoundException when there is no such
	 * request, also when the user changed the details meanwhile: that makes a new request
	 * (404)
	 * @throws lk.agritech.connect.shared.error.ConflictException when it was decided
	 * already, or when it is the administrator's own request (409)
	 */
	void approveVerification(long requestId, long adminId);

	/**
	 * Refuses a request. The user sees the reason, can correct the details and ask again.
	 * @param reason 1 to 500 characters
	 * @throws lk.agritech.connect.shared.error.InvalidInputException when the reason is
	 * missing or too long (400, field {@code reason})
	 * @throws lk.agritech.connect.shared.error.NotFoundException as for approving (404)
	 * @throws lk.agritech.connect.shared.error.ConflictException as for approving (409)
	 */
	void rejectVerification(long requestId, long adminId, String reason);

	/** The approved requests of these roles, the newest decision first (ATC-091). */
	List<VerificationRequest> findApprovedVerifications(Collection<String> roles, int limit, long offset);

	/** How many requests {@link #findApprovedVerifications} has in total. */
	long countApprovedVerifications(Collection<String> roles);

	/**
	 * Takes a verification back. A dealer or officer also loses the role and has to sign
	 * in again. A farmer or buyer keeps the role and only loses the badge.
	 * @param reason 1 to 500 characters, the user sees it
	 * @throws lk.agritech.connect.shared.error.InvalidInputException when the reason is
	 * missing or too long (400, field {@code reason})
	 * @throws lk.agritech.connect.shared.error.NotFoundException when there is no such
	 * request (404)
	 * @throws lk.agritech.connect.shared.error.ConflictException when it is not approved
	 * (409)
	 */
	void removeVerification(long requestId, long adminId, String reason);

	/**
	 * Which of these users are verified in this role now. Only this says whether a badge
	 * is shown.
	 * @param role a role name: {@code FARMER} for a seller, {@code BUYER} or
	 * {@code DEALER}
	 */
	Set<Long> findVerified(Collection<Long> userIds, String role);

	/**
	 * Where to send an email that this user asked for (ATC-087). Only for sending: never
	 * show the address to other users.
	 * @return empty for a suspended or deleted account, or one without an email address
	 */
	Optional<EmailRecipient> findEmailRecipient(long userId);

	/**
	 * The language for a push message to this user (ATC-088).
	 * @return {@code EN}, {@code SI} or {@code TA}; empty for a suspended or deleted
	 * account, which gets no news
	 */
	Optional<String> findNewsLanguage(long userId);

	/**
	 * What this user lets the people they trade with see (ATC-006), for example the other
	 * side of an order. Everything is private until the user shares it, so call it only
	 * for someone who really trades with this user.
	 * @return {@link SharedContact#NOTHING} for an unknown or blocked account
	 */
	SharedContact findSharedContact(long userId);

	/**
	 * The business of a dealer whose shop farmers may see (ATC-077).
	 * @return empty when this user is not a dealer, is not approved now, or is suspended
	 */
	Optional<ApprovedDealer> findApprovedDealer(long userId);

	/**
	 * The businesses of many dealers at once, for a search (ATC-080), with the same rules
	 * as {@link #findApprovedDealer}.
	 * @return by user ID; a user whose shop farmers may not see is left out
	 */
	Map<Long, ApprovedDealer> findApprovedDealers(Collection<Long> userIds);

}
