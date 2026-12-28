package lk.agritech.connect.admin.internal.web.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A suspended account, with the last reason.
 */
public record SuspendedUserResponse(ReportedUserResponse user, @Schema(nullable = true) String reason,
		@Schema(nullable = true) Instant suspendedAt) {

}
