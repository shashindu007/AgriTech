package lk.agritech.connect.shared.audit;

import java.time.LocalDate;

/**
 * What to look for in the audit history (ATC-097). Every part is optional; null means
 * "any".
 *
 * @param action one action, for example {@code PRICE_CORRECTED}
 * @param entity one table, for example {@code market_prices}
 * @param entityId one row of that table
 * @param actorId the person who made the changes
 * @param from the first day, in Sri Lanka time
 * @param to the last day, in Sri Lanka time
 */
public record AuditSearch(String action, String entity, Long entityId, Long actorId, LocalDate from, LocalDate to) {

	/** Everything, the newest first. */
	public static final AuditSearch ALL = new AuditSearch(null, null, null, null, null, null);

}
