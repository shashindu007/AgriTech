package lk.agritech.connect.marketplace.internal.service;

import java.util.Map;

import lk.agritech.connect.marketplace.internal.domain.ListingStatus;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.stereotype.Component;

/**
 * The one place where the marketplace records changes for the audit history (ATC-097).
 * Each method is called inside the transaction that saves the change.
 */
@Component
class MarketplaceAuditTrail {

	/** Audit action names. Never rename them: old rows keep the old name. */
	static final String LISTING_HIDDEN = "LISTING_HIDDEN";

	static final String LISTING_SHOWN_AGAIN = "LISTING_SHOWN_AGAIN";

	static final String LISTING_REMOVED = "LISTING_REMOVED";

	private final AuditLog audit;

	MarketplaceAuditTrail(AuditLog audit) {
		this.audit = audit;
	}

	void listingHidden(long listingId, ListingStatus before, long adminId, String reason) {
		record(LISTING_HIDDEN, listingId, before, ListingStatus.HIDDEN, adminId, reason);
	}

	void listingShownAgain(long listingId, ListingStatus after, long adminId, String reason) {
		record(LISTING_SHOWN_AGAIN, listingId, ListingStatus.HIDDEN, after, adminId, reason);
	}

	void listingRemoved(long listingId, ListingStatus before, long adminId, String reason) {
		record(LISTING_REMOVED, listingId, before, ListingStatus.REMOVED, adminId, reason);
	}

	private void record(String action, long listingId, ListingStatus before, ListingStatus after, long adminId,
			String reason) {
		this.audit.record(new AuditEntry(adminId, action, "produce_listings", listingId, reason,
				Map.of("status", before), Map.of("status", after)));
	}

}
