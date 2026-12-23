package lk.agritech.connect.marketplace.internal.domain;

/** Where the produce of a listing comes from (ER diagram, listing_kind). */
public enum ListingKind {

	/** From a recorded harvest. */
	HARVESTED,

	/** From a crop that is still growing: expected, not harvested yet. */
	PLANNED

}
