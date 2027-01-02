package lk.agritech.connect.inputshop.internal.web.dto;

import java.util.List;

/**
 * One page of the product search (ATC-080).
 *
 * @param page the page number, from 0
 */
public record ProductSearchResponse(List<FoundProductResponse> items, int page, int size, long totalItems,
		int totalPages) {

}
