package lk.agritech.connect.notifications.internal.web.dto;

import java.util.List;

/** One page of notifications, the newest first. {@code page} starts at 0. */
public record NotificationListResponse(List<NotificationResponse> items, int page, int size, long totalItems,
		int totalPages) {

}
