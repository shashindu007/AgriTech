package lk.agritech.connect.accounts.events;

/**
 * An administrator suspended an account (ATC-092). It is published inside the transaction
 * that saves this, so a module can stop what the user has running, for example open
 * offers.
 *
 * @param reason the user reads it
 */
public record UserSuspended(long userId, String reason) {

}
