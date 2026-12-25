package lk.agritech.connect.weather.internal.service;

import java.time.Instant;
import java.util.Map;

import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;
import lk.agritech.connect.weather.internal.domain.WarningContent;

import org.springframework.stereotype.Component;

/**
 * The one place where the weather module records changes to official warnings for the
 * audit history (ATC-035, ATC-097): adding, correcting and ending, with who, when, why,
 * before and after. Each method is called inside the transaction that saves the change.
 */
@Component
public class WarningAuditTrail {

	/** Audit action names. Never rename them: old rows keep the old name. */
	public static final String ADDED = "WEATHER_WARNING_ADDED";

	public static final String CORRECTED = "WEATHER_WARNING_CORRECTED";

	public static final String ENDED = "WEATHER_WARNING_ENDED";

	private static final String ENTITY = "weather_warnings";

	private final AuditLog audit;

	WarningAuditTrail(AuditLog audit) {
		this.audit = audit;
	}

	public void added(long id, WarningContent content, long actorId) {
		this.audit.record(new AuditEntry(actorId, ADDED, ENTITY, id, null, null, content));
	}

	public void corrected(long id, WarningContent before, WarningContent after, long actorId, String reason) {
		this.audit.record(new AuditEntry(actorId, CORRECTED, ENTITY, id, reason, before, after));
	}

	/** Its new end is {@code at}; the end it had is kept here only. */
	public void ended(long id, WarningContent before, long actorId, Instant at, String reason) {
		this.audit.record(new AuditEntry(actorId, ENDED, ENTITY, id, reason, Map.of("validUntil", before.validUntil()),
				Map.of("validUntil", at)));
	}

}
