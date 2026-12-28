package lk.agritech.connect.admin.internal.web.dto;

import java.util.List;

/**
 * One page (ATC-092).
 *
 * @param page the page number, from 0
 */
public record ReportCasePageResponse(List<ReportCaseResponse> items, int page, int size, long totalItems,
		int totalPages) {

}
