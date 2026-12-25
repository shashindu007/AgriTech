package lk.agritech.connect.guidance.internal.service;

import java.util.HashMap;
import java.util.Map;

import lk.agritech.connect.guidance.internal.domain.ArticleContent;
import lk.agritech.connect.guidance.internal.repository.AdminArticleRow;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.stereotype.Component;

/**
 * The one place where the guidance module records review steps for the audit history
 * (ATC-042, ATC-097): publishing, sending back, correcting and archiving, with who, when,
 * why and, for a correction, before and after. Each method is called inside the
 * transaction that saves the change, so a failed audit write also undoes it.
 */
@Component
public class GuidanceAuditTrail {

	/** Audit action names. Never rename them: old rows keep the old name. */
	public static final String PUBLISHED = "GUIDANCE_PUBLISHED";

	public static final String SENT_BACK = "GUIDANCE_SENT_BACK";

	public static final String CORRECTED = "GUIDANCE_CORRECTED";

	public static final String ARCHIVED = "GUIDANCE_ARCHIVED";

	private static final String ENTITY = "guidance_articles";

	private final AuditLog audit;

	GuidanceAuditTrail(AuditLog audit) {
		this.audit = audit;
	}

	public void published(AdminArticleRow article, long actorId) {
		record(PUBLISHED, article, actorId, null, null, withSafetyCheck(article));
	}

	public void sentBack(AdminArticleRow article, long actorId, String reason) {
		record(SENT_BACK, article, actorId, reason, null, null);
	}

	public void corrected(ArticleContent before, AdminArticleRow after, long actorId, String reason) {
		record(CORRECTED, after, actorId, reason, Map.of("content", before), withSafetyCheck(after));
	}

	public void archived(AdminArticleRow article, long actorId, String reason) {
		record(ARCHIVED, article, actorId, reason, null, null);
	}

	private void record(String action, AdminArticleRow article, long actorId, String reason, Object before,
			Object after) {
		this.audit.record(new AuditEntry(actorId, action, ENTITY, article.id(), reason, before, after));
	}

	private static Map<String, Object> withSafetyCheck(AdminArticleRow article) {
		// Not Map.of: most articles need no safety check, so this can be null
		Map<String, Object> values = new HashMap<>();
		values.put("content", article.content());
		values.put("safetyCheckedBy", article.safetyCheckedBy());
		return values;
	}

}
