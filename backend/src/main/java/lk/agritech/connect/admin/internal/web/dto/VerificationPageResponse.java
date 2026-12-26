package lk.agritech.connect.admin.internal.web.dto;

import java.util.List;

/**
 * One page of verification requests (ATC-090, ATC-091).
 *
 * @param page the page number, from 0
 */
public record VerificationPageResponse(List<VerificationItemResponse> items, int page, int size, long totalItems,
		int totalPages) {

}
