package lk.agritech.connect.guidance.internal.service;

import java.time.Instant;

import lk.agritech.connect.guidance.internal.domain.AnnouncementContent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;

/**
 * Records changes to announcements for the audit history (ATC-095): who, when, why,
 * before and after.
 * <p>
 * The shared audit service (ATC-097) is not merged yet, so each step is one structured
 * line in the application log, as for weather warnings. <b>When it is merged</b>, only
 * the body of {@code write} changes. Call it inside the transaction that saves the
 * change.
 */
@Component
public class AnnouncementAuditTrail {

	/** A logger of its own, so the audit lines are easy to find and keep. */
	private static final Logger log = LoggerFactory.getLogger("audit.announcements");

	/** Audit action names. Keep them when moving to ATC-097. */
	public static final String PUBLISHED = "ANNOUNCEMENT_PUBLISHED";

	public static final String CORRECTED = "ANNOUNCEMENT_CORRECTED";

	public static final String ENDED = "ANNOUNCEMENT_ENDED";

	public void published(long id, AnnouncementContent content, long actorId, Instant at) {
		write(PUBLISHED, id, null, content, actorId, at, null);
	}

	public void corrected(long id, AnnouncementContent before, AnnouncementContent after, long actorId, Instant at,
			String reason) {
		write(CORRECTED, id, before, after, actorId, at, reason);
	}

	public void ended(long id, AnnouncementContent before, long actorId, Instant at, String reason) {
		write(ENDED, id, before, null, actorId, at, reason);
	}

	private static void write(String action, long id, AnnouncementContent before, AnnouncementContent after,
			long actorId, Instant at, String reason) {
		log.atInfo()
			.addKeyValue("action", action)
			.addKeyValue("entity", "announcements")
			.addKeyValue("entityId", id)
			.addKeyValue("actorId", actorId)
			.addKeyValue("at", at)
			.addKeyValue("reason", reason)
			.addKeyValue("before", before)
			.addKeyValue("after", after)
			.log("{} {} by user {}", action, id, actorId);
	}

}
