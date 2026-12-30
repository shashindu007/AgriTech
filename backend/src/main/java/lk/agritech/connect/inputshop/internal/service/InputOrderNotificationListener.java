package lk.agritech.connect.inputshop.internal.service;

import java.util.HashMap;
import java.util.Map;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.inputshop.internal.domain.InputOrder;
import lk.agritech.connect.inputshop.internal.domain.InputOrderPlaced;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatusChanged;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Tells the dealer about a new order (ATC-082) and the farmer about every new status
 * (ATC-083). It runs inside the transaction of the change, so there is never news about a
 * change that was undone.
 */
@Component
class InputOrderNotificationListener {

	private final NotificationsApi notifications;

	private final AccountsApi accounts;

	InputOrderNotificationListener(NotificationsApi notifications, AccountsApi accounts) {
		this.notifications = notifications;
		this.accounts = accounts;
	}

	@EventListener
	void on(InputOrderPlaced event) {
		InputOrder order = event.order();
		// INPUT_ORDER_RECEIVED or INPUT_ENQUIRY_RECEIVED
		Map<String, String> params = Map.of("result", "INPUT_" + order.kind() + "_RECEIVED", "product",
				event.productName());
		this.notifications.send(new NewNotification(order.dealerId(), NotificationType.ORDER_STATUS, params,
				"/shop/orders/" + order.id(), "input-order:" + order.id() + ":NEW"));
	}

	@EventListener
	void on(InputOrderStatusChanged event) {
		InputOrder order = event.before();
		Map<String, String> params = new HashMap<>();
		// For example INPUT_ORDER_READY or INPUT_ENQUIRY_COMPLETED
		params.put("result", "INPUT_" + order.kind() + "_" + event.status());
		this.accounts.findApprovedDealer(order.dealerId())
			.ifPresent((dealer) -> params.put("dealer", dealer.businessName()));
		if (event.reason() != null) {
			params.put("reason", event.reason());
		}
		// An order never comes back to an earlier status, so each one is news only once
		this.notifications.send(new NewNotification(order.farmerId(), NotificationType.ORDER_STATUS, params,
				"/supplies/orders/" + order.id(), "input-order:" + order.id() + ":" + event.status()));
	}

}
