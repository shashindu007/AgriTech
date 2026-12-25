package lk.agritech.connect.prices.internal.web.dto;

import java.util.List;

/**
 * One page of the imports with problems (ATC-094), newest first.
 *
 * @param page the page number, from 0
 */
public record PriceImportProblemListResponse(List<PriceImportProblemResponse> items, int page, int size,
		long totalItems, int totalPages) {

}
