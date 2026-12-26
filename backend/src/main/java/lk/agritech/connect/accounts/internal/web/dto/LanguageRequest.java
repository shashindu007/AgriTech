package lk.agritech.connect.accounts.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * The language the signed-in user wants (ATC-005).
 *
 * @param language {@code SI}, {@code EN} or {@code TA}, in any upper or lower case; saved
 * in upper case
 */
public record LanguageRequest(@NotNull(message = RegisterFarmerRequest.LANGUAGE) @Schema(allowableValues = {
		"SI", "EN", "TA" }) @Pattern(regexp = "(?i)SI|TA|EN",
				message = RegisterFarmerRequest.LANGUAGE) String language){

}
