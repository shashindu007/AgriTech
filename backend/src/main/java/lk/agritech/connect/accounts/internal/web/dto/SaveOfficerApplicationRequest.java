package lk.agritech.connect.accounts.internal.web.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Corrected details of an agricultural officer who is not approved yet (ATC-008).
 *
 * @param fileIds photos of documents that were uploaded before, at most 3
 */
public record SaveOfficerApplicationRequest(
		@NotNull(message = RegisterFarmerRequest.NAME_SIZE) @Size(min = 2, max = 100,
				message = RegisterFarmerRequest.NAME_SIZE) @Pattern(regexp = RegisterFarmerRequest.NO_CONTROL_CHARS,
						message = RegisterFarmerRequest.NAME_INVALID) String fullName,
		@NotNull @Valid OfficerDetails profile, @NotNull @Size(max = ApplicationResponse.MAX_FILES,
				message = ApplicationResponse.TOO_MANY_FILES) List<@NotNull Long> fileIds) {

	public SaveOfficerApplicationRequest {
		fullName = (fullName != null) ? fullName.strip() : null;
	}

}
