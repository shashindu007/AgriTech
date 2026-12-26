package lk.agritech.connect.admin.internal.web.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.admin.internal.domain.ReportReason;

/**
 * What one user reported.
 */
public record ReportEntryResponse(long id, ReportReason reason, @Schema(nullable = true) String details,
		String reporterName, Instant createdAt) {

}
