package lk.agritech.connect.guidance.internal.service;

import java.time.Instant;
import java.util.Map;

import lk.agritech.connect.guidance.internal.domain.AnnouncementContent;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.stereotype.Component;

/**
 * The one place where the guidance module records changes to announcements for the audit
 * history (ATC-095, ATC-097): publishing, correcting and ending, with who, when, why,
 * before and after. Each method is called inside the transaction that saves the change.
 */
@Component
public class AnnouncementAuditTrail {

	/** Audit action names. Never rename them: old rows keep the old name. */
	public static final String PUBLISHED = "ANNOUNCEMENT_PUBLISHED";

	public static final String CORRECTED = "ANNOUNCEMENT_CORRECTED";

	public static final String ENDED = "ANNOUNCEMENT_ENDED";

	private static final String ENTITY = "announcements";

	private final AuditLog audit;

	AnnouncementAuditTrail(AuditLog audit) {
		this.audit = audit;
	}

	public void published(long id, AnnouncementContent content, long actorId) {
		this.audit.record(new AuditEntry(actorId, PUBLISHED, ENTITY, id, null, null, content));
	}

	public void corrected(long id, AnnouncementContent before, AnnouncementContent after, long actorId, String reason) {
		this.audit.record(new AuditEntry(actorId, CORRECTED, ENTITY, id, reason, before, after));
	}

	/** It ends at {@code at}; its last day before that is kept here only. */
	public void ended(long id, AnnouncementContent before, long actorId, Instant at, String reason) {
		this.audit.record(new AuditEntry(actorId, ENDED, ENTITY, id, reason, Map.of("endsOn", before.endsOn()),
				Map.of("endedAt", at)));
	}

}
