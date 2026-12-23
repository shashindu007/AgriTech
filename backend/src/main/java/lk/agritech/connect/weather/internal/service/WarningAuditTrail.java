package lk.agritech.connect.weather.internal.service;

import java.time.Instant;

import lk.agritech.connect.weather.internal.domain.WarningContent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;

/**
 * The one place where the weather module records changes to official warnings for the
 * audit history (ATC-035): adding, correcting and ending, with who, when, why, before and
 * after.
 * <p>
 * The {@code audit_logs} table and the shared audit service come with ATC-097 and do not
 * exist yet, so for now each step is one structured line in the application log, as in
 * the prices and guidance modules. <b>When ATC-097 is merged</b>, only the bodies here
 * change. Each method is called inside the transaction that saves the change.
 */
@Component
public class WarningAuditTrail {

	/** A logger of its own, so the audit lines are easy to find and keep. */
	private static final Logger log = LoggerFactory.getLogger("audit.weather");

	/** Audit action names. Keep them when moving to ATC-097. */
	public static final String ADDED = "WEATHER_WARNING_ADDED";

	public static final String CORRECTED = "WEATHER_WARNING_CORRECTED";

	public static final String ENDED = "WEATHER_WARNING_ENDED";

	private static final String ENTITY = "weather_warnings";

	public void added(long id, WarningContent content, long actorId, Instant at) {
		log.atInfo()
			.addKeyValue("action", ADDED)
			.addKeyValue("entity", ENTITY)
			.addKeyValue("entityId", id)
			.addKeyValue("actorId", actorId)
			.addKeyValue("at", at)
			.addKeyValue("after", content)
			.log("Weather warning {} added by user {}", id, actorId);
	}

	public void corrected(long id, WarningContent before, WarningContent after, long actorId, Instant at,
			String reason) {
		log.atInfo()
			.addKeyValue("action", CORRECTED)
			.addKeyValue("entity", ENTITY)
			.addKeyValue("entityId", id)
			.addKeyValue("actorId", actorId)
			.addKeyValue("at", at)
			.addKeyValue("reason", reason)
			.addKeyValue("before", before)
			.addKeyValue("after", after)
			.log("Weather warning {} corrected by user {}", id, actorId);
	}

	/** Its new end is {@code at}; the end it had is kept here only. */
	public void ended(long id, WarningContent before, long actorId, Instant at, String reason) {
		log.atInfo()
			.addKeyValue("action", ENDED)
			.addKeyValue("entity", ENTITY)
			.addKeyValue("entityId", id)
			.addKeyValue("actorId", actorId)
			.addKeyValue("at", at)
			.addKeyValue("reason", reason)
			.addKeyValue("validUntilBefore", before.validUntil())
			.log("Weather warning {} ended by user {}", id, actorId);
	}

}
