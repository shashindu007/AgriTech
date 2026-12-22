package lk.agritech.connect.guidance.internal.service;

import lk.agritech.connect.guidance.internal.domain.ArticleContent;
import lk.agritech.connect.guidance.internal.repository.AdminArticleRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;

/**
 * The one place where the guidance module records review steps for the audit history
 * (ATC-042): publishing, sending back, correcting and archiving, with who, when, why and,
 * for a correction, before and after.
 * <p>
 * The {@code audit_logs} table and the shared audit service come with ATC-097 and do not
 * exist yet, so for now each step is written to the application log as one structured
 * line, as the prices module does ({@code PriceAuditTrail}).
 * <p>
 * <b>When ATC-097 is merged</b>, only the bodies here change: call the shared audit
 * service with the same values. Each method is called inside the transaction that saves
 * the change, so a failed audit write will also undo it.
 */
@Component
public class GuidanceAuditTrail {

	/** A logger of its own, so the audit lines are easy to find and keep. */
	private static final Logger log = LoggerFactory.getLogger("audit.guidance");

	/** Audit action names. Keep them when moving to ATC-097. */
	public static final String PUBLISHED = "GUIDANCE_PUBLISHED";

	public static final String SENT_BACK = "GUIDANCE_SENT_BACK";

	public static final String CORRECTED = "GUIDANCE_CORRECTED";

	public static final String ARCHIVED = "GUIDANCE_ARCHIVED";

	private static final String ENTITY = "guidance_articles";

	public void published(AdminArticleRow article, long actorId) {
		log.atInfo()
			.addKeyValue("action", PUBLISHED)
			.addKeyValue("entity", ENTITY)
			.addKeyValue("entityId", article.id())
			.addKeyValue("actorId", actorId)
			.addKeyValue("at", article.updatedAt())
			.addKeyValue("source", article.content().sourceName())
			.addKeyValue("safetyCheckedBy", article.safetyCheckedBy())
			.log("Guidance article {} published by user {}", article.id(), actorId);
	}

	public void sentBack(AdminArticleRow article, long actorId, String reason) {
		log.atInfo()
			.addKeyValue("action", SENT_BACK)
			.addKeyValue("entity", ENTITY)
			.addKeyValue("entityId", article.id())
			.addKeyValue("actorId", actorId)
			.addKeyValue("at", article.updatedAt())
			.addKeyValue("reason", reason)
			.log("Guidance article {} sent back to draft by user {}", article.id(), actorId);
	}

	public void corrected(ArticleContent before, AdminArticleRow after, long actorId, String reason) {
		log.atInfo()
			.addKeyValue("action", CORRECTED)
			.addKeyValue("entity", ENTITY)
			.addKeyValue("entityId", after.id())
			.addKeyValue("actorId", actorId)
			.addKeyValue("at", after.updatedAt())
			.addKeyValue("reason", reason)
			.addKeyValue("before", before)
			.addKeyValue("after", after.content())
			.addKeyValue("safetyCheckedBy", after.safetyCheckedBy())
			.log("Published guidance article {} corrected by user {}", after.id(), actorId);
	}

	public void archived(AdminArticleRow article, long actorId, String reason) {
		log.atInfo()
			.addKeyValue("action", ARCHIVED)
			.addKeyValue("entity", ENTITY)
			.addKeyValue("entityId", article.id())
			.addKeyValue("actorId", actorId)
			.addKeyValue("at", article.updatedAt())
			.addKeyValue("reason", reason)
			.log("Guidance article {} archived by user {}", article.id(), actorId);
	}

}
