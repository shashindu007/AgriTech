package lk.agritech.connect.accounts.internal.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * New details of the signed-in buyer (ATC-007).
 *
 * @param fullName the name of the person
 */
public record SaveBuyerProfileRequest(
		@NotNull(message = RegisterFarmerRequest.NAME_SIZE) @Size(min = 2, max = 100,
				message = RegisterFarmerRequest.NAME_SIZE) @Pattern(regexp = RegisterFarmerRequest.NO_CONTROL_CHARS,
						message = RegisterFarmerRequest.NAME_INVALID) String fullName,
		@NotNull @Valid BuyerDetails profile) {

	public SaveBuyerProfileRequest {
		fullName = (fullName != null) ? fullName.strip() : null;
	}

}
