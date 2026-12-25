package lk.agritech.connect.accounts.internal.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * New details of the signed-in farmer (ATC-004).
 *
 * @param fullName the name of the person
 */
public record SaveFarmerProfileRequest(
		@NotNull(message = RegisterFarmerRequest.NAME_SIZE) @Size(min = 2, max = 100,
				message = RegisterFarmerRequest.NAME_SIZE) @Pattern(regexp = RegisterFarmerRequest.NO_CONTROL_CHARS,
						message = RegisterFarmerRequest.NAME_INVALID) String fullName,
		@NotNull @Valid FarmerDetails profile) {

	public SaveFarmerProfileRequest {
		fullName = (fullName != null) ? fullName.strip() : null;
	}

	/** Never print the phone number, for example in a log line. */
	@Override
	public String toString() {
		return "SaveFarmerProfileRequest[profile=****]";
	}

}
