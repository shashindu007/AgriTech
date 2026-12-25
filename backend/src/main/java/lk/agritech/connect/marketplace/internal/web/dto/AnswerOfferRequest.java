package lk.agritech.connect.marketplace.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** The farmer accepts or rejects an offer (ATC-066). */
public record AnswerOfferRequest(@Schema(
		description = "The revisionNo of the offer the farmer looked at. When the buyer changed the offer after that, "
				+ "the answer is refused (409).") @NotNull(
						message = "Send the revision number of the offer.") Integer revisionNo) {

}
