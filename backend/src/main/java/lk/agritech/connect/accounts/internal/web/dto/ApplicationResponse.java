package lk.agritech.connect.accounts.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.accounts.internal.domain.Role;

/**
 * The signed-in user's own application to work as a dealer or officer (ATC-008).
 *
 * @param role {@code DEALER} or {@code OFFICER}
 * @param dealer the details of a dealer, or null
 * @param officer the details of an officer, or null
 * @param fileIds photos of documents that belong to the newest request
 * @param verification the decision, or that there is none yet
 */
public record ApplicationResponse(@Schema(allowableValues = {
		"DEALER", "OFFICER" }) Role role, String fullName, @Schema(nullable = true) DealerDetails dealer,
		@Schema(nullable = true) OfficerDetails officer, List<Long> fileIds, VerificationResponse verification){

	static final int MAX_FILES = 3;

	static final String TOO_MANY_FILES = "Add at most 3 photos.";

}
