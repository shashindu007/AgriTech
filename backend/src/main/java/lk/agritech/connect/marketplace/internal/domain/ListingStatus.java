package lk.agritech.connect.marketplace.internal.domain;

/**
 * The status of a listing (ER diagram). A new listing is a draft, which only its farmer
 * can see. Publishing, pausing and closing come with ATC-056.
 */
public enum ListingStatus {

	DRAFT, ACTIVE, PAUSED, SOLD_OUT, CLOSED, REMOVED

}
