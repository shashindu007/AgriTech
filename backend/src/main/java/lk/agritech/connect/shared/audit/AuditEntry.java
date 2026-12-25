package lk.agritech.connect.shared.audit;

/**
 * One important change for the audit history (ATC-097).
 *
 * @param actorId who made the change, or null when the system did
 * @param action what happened, for example {@code PRICE_CORRECTED}. Never rename one that
 * was used: old rows keep the old name
 * @param entity the table of the changed row, for example {@code market_prices}
 * @param entityId the changed row
 * @param reason in the words of the actor, or null
 * @param before the values before, as a record or map, or null. Leave out passwords,
 * tokens, phone numbers and farm locations: these rows can never be deleted
 * @param after the values after, in the same way
 */
public record AuditEntry(Long actorId, String action, String entity, long entityId, String reason, Object before,
		Object after) {

	/** Never print the values, for example in a log line. */
	@Override
	public String toString() {
		return "AuditEntry[action=" + this.action + ", entity=" + this.entity + ", entityId=" + this.entityId + "]";
	}

}
