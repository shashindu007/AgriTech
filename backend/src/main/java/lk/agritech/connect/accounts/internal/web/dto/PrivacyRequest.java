package lk.agritech.connect.accounts.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * What the signed-in user lets the people they trade with see (ATC-006). Each one is
 * false until the user chooses it.
 */
public record PrivacyRequest(@NotNull(message = CHOOSE) Boolean shareName,
		@NotNull(message = CHOOSE) Boolean sharePhone, @NotNull(message = CHOOSE) Boolean shareEmail,
		@NotNull(message = CHOOSE) @Schema(
				description = "Farmers only: the village of the farmer profile.") Boolean shareVillage) {

	static final String CHOOSE = "Choose yes or no.";

}
