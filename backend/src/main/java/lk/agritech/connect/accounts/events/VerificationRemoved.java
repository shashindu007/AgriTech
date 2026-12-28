package lk.agritech.connect.accounts.events;

/**
 * An administrator took a verification back (ATC-091). It is published inside the
 * transaction of the removal.
 *
 * @param requestId the request that was approved
 * @param userId who lost the badge
 * @param role the role name, for example {@code DEALER}
 * @param reason why, as the administrator wrote it
 */
public record VerificationRemoved(long requestId, long userId, String role, String reason) {

}
