package lk.agritech.connect.admin.internal.web.dto;

import java.time.Instant;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One change in the audit history, for administrators (ATC-097).
 *
 * @param id the row; a higher ID is a later change
 * @param actorId who made the change, or null when the system did
 * @param actorName the name of that user now, or null for the system or a removed account
 * @param action what happened, for example {@code PRICE_CORRECTED}
 * @param entity the table of the changed record, for example {@code market_prices}
 * @param entityId the changed record
 * @param reason in the words of the actor, or null
 * @param before the values before, or null
 * @param after the values after, or null
 * @param createdAt when the change was saved
 */
public record AuditLogEntryResponse(long id, @Schema(nullable = true) Long actorId,
		@Schema(nullable = true) String actorName, String action, String entity, long entityId,
		@Schema(nullable = true) String reason, @Schema(nullable = true) Map<String, Object> before,
		@Schema(nullable = true) Map<String, Object> after, Instant createdAt) {

}
