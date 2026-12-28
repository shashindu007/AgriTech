package lk.agritech.connect.marketplace;

/**
 * The listings an administrator can look through (ATC-093). Drafts are missing on
 * purpose: they were never public. A closed listing is over, so there is nothing to
 * moderate.
 */
public enum ModeratedStatus {

	ACTIVE, PAUSED, SOLD_OUT, HIDDEN, REMOVED

}
