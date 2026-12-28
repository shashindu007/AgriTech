package lk.agritech.connect.admin.internal.service;

import java.util.Map;

import lk.agritech.connect.admin.internal.domain.ReportTarget;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.stereotype.Component;

/**
 * Records the decisions that change nothing in another module (ATC-092). The accounts and
 * marketplace modules record a suspension and a hidden or removed listing themselves. The
 * text of a report never comes here: these rows cannot be deleted.
 */
@Component
class ModerationAuditTrail {

	/** Audit action names. Never rename them: old rows keep the old name. */
	static final String USER_WARNED = "USER_WARNED";

	static final String REPORTS_DISMISSED = "REPORTS_DISMISSED";

	static final String REPORTS_ALREADY_HANDLED = "REPORTS_ALREADY_HANDLED";

	private final AuditLog audit;

	ModerationAuditTrail(AuditLog audit) {
		this.audit = audit;
	}

	void warned(long userId, long adminId, String reason) {
		this.audit.record(new AuditEntry(adminId, USER_WARNED, "users", userId, reason, null, null));
	}

	void dismissed(ReportTarget type, long targetId, int reports, long adminId, String reason) {
		String entity = (type == ReportTarget.LISTING) ? "produce_listings" : "users";
		this.audit.record(
				new AuditEntry(adminId, REPORTS_DISMISSED, entity, targetId, reason, null, Map.of("reports", reports)));
	}

	void alreadyHandled(long listingId, int reports, long adminId, String reason) {
		this.audit.record(new AuditEntry(adminId, REPORTS_ALREADY_HANDLED, "produce_listings", listingId, reason, null,
				Map.of("reports", reports)));
	}

}
