package lk.agritech.connect.accounts.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The lists the sign-up form offers (ATC-001). Open without a token, so it holds no
 * personal data.
 *
 * @param districts the districts still offered (an administrator can deactivate one), in
 * the official order
 */
public record RegisterFormOptionsResponse(List<District> districts) {

	/** {@code nameTa} is null until the Tamil name is checked. */
	public record District(short id, String nameEn, String nameSi, @Schema(nullable = true) String nameTa) {

	}

}
