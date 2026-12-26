package lk.agritech.connect.shared.audit;

import java.time.Instant;
import java.util.Map;

/**
 * One row of the audit history, as it was saved (ATC-097).
 *
 * @param id the row; a higher ID is a later change
 * @param actorId who made the change, or null when the system did
 * @param action what happened, for example {@code PLOT_CHANGED}
 * @param entity the table of the changed row, for example {@code plots}
 * @param entityId the changed row
 * @param reason in the words of the actor, or null
 * @param before the values before, or null
 * @param after the values after, or null
 * @param createdAt when the change was saved
 */
public record AuditRecord(long id, Long actorId, String action, String entity, long entityId, String reason,
		Map<String, Object> before, Map<String, Object> after, Instant createdAt) {

	/** Never print the values, for example in a log line. */
	@Override
	public String toString() {
		return "AuditRecord[id=" + this.id + ", action=" + this.action + ", entity=" + this.entity + ", entityId="
				+ this.entityId + "]";
	}

}
