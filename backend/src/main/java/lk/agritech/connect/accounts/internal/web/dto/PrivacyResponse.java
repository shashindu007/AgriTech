package lk.agritech.connect.accounts.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.accounts.SharedContact;

/**
 * The privacy choices of the signed-in user (ATC-006) and what they show.
 *
 * @param preview exactly what the people the user trades with see now, made by the same
 * rule as for other modules
 */
public record PrivacyResponse(boolean shareName, boolean sharePhone, boolean shareEmail, boolean shareVillage,
		@Schema(description = "What the people I trade with see now; null fields are hidden.") SharedContact preview) {

}
