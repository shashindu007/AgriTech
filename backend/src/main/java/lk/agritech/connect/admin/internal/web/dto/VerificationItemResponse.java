package lk.agritech.connect.admin.internal.web.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A verification request with everything an administrator needs to decide (ATC-090,
 * ATC-091).
 */
public record VerificationItemResponse(long id, @Schema(allowableValues = {
		"FARMER", "BUYER", "DEALER", "OFFICER" }) String role, String fullName, String email,
		@Schema(nullable = true) String phone, Instant requestedAt, @Schema(nullable = true) String businessName,
		@Schema(nullable = true) String registrationNumber, @Schema(nullable = true) String officerNumber,
		int districtId, @Schema(nullable = true) String serviceArea, @Schema(nullable = true) String village,
		@Schema(nullable = true) Integer farmingSince,
		@Schema(description = "Photos of documents, opened with GET /api/shared/files/{id}.") List<Long> fileIds,
		@Schema(description = "My own request. Another administrator has to decide it.") boolean own){

}
