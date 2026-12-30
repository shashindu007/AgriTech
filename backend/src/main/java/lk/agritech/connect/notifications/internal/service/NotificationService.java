package lk.agritech.connect.notifications.internal.service;

import java.util.List;

import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.notifications.SendResult;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries;
import lk.agritech.connect.notifications.internal.repository.NotificationQueries;
import lk.agritech.connect.notifications.internal.repository.PreferenceQueries.SavedChoice;
import lk.agritech.connect.notifications.internal.web.dto.NotificationListResponse;
import lk.agritech.connect.notifications.internal.web.dto.NotificationResponse;
import lk.agritech.connect.notifications.internal.web.dto.UnreadCountResponse;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The notification centre (ATC-085): each user sees only their own notifications. */
@Service
public class NotificationService implements NotificationsApi {

	private final NotificationQueries notifications;

	private final PreferenceService preferences;

	private final DeliveryQueries deliveries;

	NotificationService(NotificationQueries notifications, PreferenceService preferences, DeliveryQueries deliveries) {
		this.notifications = notifications;
		this.deliveries = deliveries;
		this.preferences = preferences;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public SendResult send(NewNotification notification) {
		SavedChoice choice = this.preferences.choice(notification.userId(), notification.type());
		if (!choice.inApp()) {
			return SendResult.SWITCHED_OFF;
		}
		Long id = this.notifications.insert(notification).orElse(null);
		if (id == null) {
			return SendResult.ALREADY_SENT;
		}
		if (choice.email()) {
			this.deliveries.addEmail(id);
		}
		if (choice.push()) {
			this.deliveries.addPush(id, notification.userId());
		}
		return SendResult.SENT;
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isWanted(long userId, NotificationType type) {
		return this.preferences.choice(userId, type).inApp();
	}

	/** One page of my notifications, the newest first. */
	@Transactional(readOnly = true)
	public NotificationListResponse list(long userId, int page, int size) {
		List<NotificationResponse> items = this.notifications.findPage(userId, size, (long) page * size)
			.stream()
			.map((row) -> new NotificationResponse(row.id(), row.type(), row.params(), row.link(), row.createdAt(),
					row.read()))
			.toList();
		long totalItems = this.notifications.count(userId);
		int totalPages = (int) ((totalItems + size - 1) / size);
		return new NotificationListResponse(items, page, size, totalItems, totalPages);
	}

	@Transactional(readOnly = true)
	public UnreadCountResponse unreadCount(long userId) {
		return new UnreadCountResponse(this.notifications.countUnread(userId));
	}

	/**
	 * Marking twice is fine.
	 * @throws NotFoundException when it is not this user's notification (404)
	 */
	@Transactional
	public UnreadCountResponse markRead(long id, long userId) {
		if (!this.notifications.markRead(id, userId)) {
			throw new NotFoundException("Notification");
		}
		return unreadCount(userId);
	}

	/**
	 * @param upToId the newest notification the user saw, so one that arrived a moment
	 * ago stays unread
	 */
	@Transactional
	public UnreadCountResponse markAllRead(long userId, long upToId) {
		this.notifications.markAllRead(userId, upToId);
		return unreadCount(userId);
	}

}
