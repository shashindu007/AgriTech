package lk.agritech.connect.marketplace.internal.web.dto;

import java.util.List;

import lk.agritech.connect.marketplace.internal.domain.OfferStatus;

/**
 * One page of a buyer's offers in a status, the newest first (ATC-073).
 *
 * @param page the page number, from 0
 * @param totalItems all offers in this status
 * @param counts how many offers there are in every status, also when there are none
 */
public record MyOffersResponse(List<MyOfferResponse> items, int page, int size, long totalItems, int totalPages,
		List<StatusCount> counts) {

	public record StatusCount(OfferStatus status, long count) {

	}

}
