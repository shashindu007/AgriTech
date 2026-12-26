package lk.agritech.connect.admin.internal.web.dto;

import java.util.List;

/**
 * One page of the audit history, the newest first (ATC-097).
 *
 * @param page the page number, from 0
 * @param totalItems all changes that match the search
 */
public record AuditLogPageResponse(List<AuditLogEntryResponse> items, int page, int size, long totalItems,
		int totalPages) {

}
