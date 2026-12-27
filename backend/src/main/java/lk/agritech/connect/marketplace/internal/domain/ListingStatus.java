package lk.agritech.connect.marketplace.internal.domain;

/**
 * The status of a listing (ER diagram). A new listing is a draft, which only its farmer
 * can see. The farmer publishes, pauses and closes it (ATC-056). Only an administrator
 * hides it, shows it again (ATC-092) or removes it (ATC-093).
 */
public enum ListingStatus {

	DRAFT, ACTIVE, PAUSED, SOLD_OUT, CLOSED, HIDDEN, REMOVED;

	/**
	 * The farmer can edit, publish, pause or close a listing only while it is open. Sold
	 * out, closed and removed are final for the farmer. Only a cancelled order opens a
	 * sold out listing again (ATC-074).
	 */
	public boolean isOpen() {
		return this == DRAFT || this == ACTIVE || this == PAUSED;
	}

	/**
	 * What is not sold went back to the harvest. A hidden listing still holds its
	 * quantity, because it can come back.
	 */
	public boolean isEnded() {
		return this == CLOSED || this == REMOVED;
	}

	/**
	 * A part can be sold from a published listing (ATC-061). Also while it is paused:
	 * that stops new offers, but the farmer can still accept one that was already there.
	 */
	public boolean canSell() {
		return this == ACTIVE || this == PAUSED;
	}

	/**
	 * An administrator can remove what was public and is not over (ATC-093). Also a sold
	 * out listing, because a cancelled order would open it again.
	 */
	public boolean canBeRemoved() {
		return canSell() || this == SOLD_OUT || this == HIDDEN;
	}

	/**
	 * @return whether the farmer can move a listing from this status to the next one
	 */
	public boolean canBecome(ListingStatus next) {
		return switch (next) {
			case ACTIVE -> this == DRAFT || this == PAUSED;
			case PAUSED -> this == ACTIVE;
			case CLOSED -> isOpen();
			default -> false;
		};
	}

}
