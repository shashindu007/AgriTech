package lk.agritech.connect.marketplace.internal.web.dto;

import java.util.List;

/** One of the farmer's listings with all its open offers, to compare them (ATC-065). */
public record ReceivedOffersResponse(ListingResponse listing, List<ReceivedOfferResponse> offers) {

}
