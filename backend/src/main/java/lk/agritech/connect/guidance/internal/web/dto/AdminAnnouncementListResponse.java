package lk.agritech.connect.guidance.internal.web.dto;

import java.util.List;

/**
 * One page of the administrators' announcement list (ATC-095).
 *
 * @param page the page number, from 0
 */
public record AdminAnnouncementListResponse(List<AdminAnnouncementResponse> items, int page, int size, long totalItems,
		int totalPages) {

}
