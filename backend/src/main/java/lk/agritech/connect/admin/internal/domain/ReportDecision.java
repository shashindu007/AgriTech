package lk.agritech.connect.admin.internal.domain;

/** How an administrator can answer a report (ATC-092, ATC-093). */
public enum ReportDecision {

	DISMISS, WARN, HIDE_LISTING, REMOVE_LISTING, SUSPEND_USER;

	/**
	 * A seller can be reported from several listings. This decision is about one of them,
	 * so it answers only the reports that name that listing.
	 */
	public boolean isAboutOneListing() {
		return this == HIDE_LISTING || this == REMOVE_LISTING;
	}

}
