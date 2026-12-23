package lk.agritech.connect.marketplace.internal.domain;

/** The order of the produce search (ATC-058). Exact matches always come first. */
public enum ListingSort {

	/** The last created listing first. */
	NEWEST,

	/**
	 * What can be collected first. Harvested produce is ready now. Planned produce that
	 * is late comes last, because nobody knows when it is ready.
	 */
	SOONEST

}
