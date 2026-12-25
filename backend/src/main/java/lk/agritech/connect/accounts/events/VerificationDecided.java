package lk.agritech.connect.accounts.events;

/**
 * An administrator approved or refused a verification request (ATC-008). It is published
 * inside the transaction of the decision.
 *
 * @param requestId the request, a different one each time the user asks
 * @param userId who asked
 * @param role the role name, for example {@code DEALER}
 * @param approved {@code false} when it was refused
 * @param reason why it was refused, or null when approved
 */
public record VerificationDecided(long requestId, long userId, String role, boolean approved, String reason) {

}
