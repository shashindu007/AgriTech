package lk.agritech.connect.accounts.internal.web.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.accounts.internal.domain.VerificationStatus;

/**
 * The state of the user's own verification in one role.
 *
 * @param status only {@code APPROVED} means verified
 * @param reason what the administrator wrote, or null
 * @param requestedAt when the user asked, or null when never
 */
public record VerificationResponse(VerificationStatus status, @Schema(nullable = true) String reason,
		@Schema(nullable = true) Instant requestedAt) {

	/** For someone who never asked. */
	public static final VerificationResponse NONE = new VerificationResponse(VerificationStatus.NONE, null, null);

}
