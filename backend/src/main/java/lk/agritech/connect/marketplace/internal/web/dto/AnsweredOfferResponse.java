package lk.agritech.connect.marketplace.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.marketplace.internal.domain.OfferStatus;

/** An offer after the farmer's answer (ATC-066). */
public record AnsweredOfferResponse(long id, OfferStatus status,
		@Schema(nullable = true, description = "The new order. Only for an accepted offer.") Long orderId) {

}
