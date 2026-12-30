package lk.agritech.connect.inputshop.internal.service;

import java.util.HashMap;
import java.util.Map;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.inputshop.internal.domain.InputOrder;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatusChanged;
import lk.agritech.connect.inputshop.internal.repository.DealerShopQueries;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Tells the farmer about every new status of an order (ATC-083). It runs inside the
 * transaction of the change, so there is never news about a change that was undone.
 */
@Component
class InputOrderNotificationListener {

	private final NotificationsApi notifications;

	private final AccountsApi accounts;

	private final DealerShopQueries shops;

	InputOrderNotificationListener(NotificationsApi notifications, AccountsApi accounts, DealerShopQueries shops) {
		this.notifications = notifications;
		this.accounts = accounts;
		this.shops = shops;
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
				page(order.dealerId()), "input-order:" + order.id() + ":" + event.status()));
	}

	/**
	 * The shop says where to collect the supplies. The farmer has no page with these
	 * orders yet: use that one here when it comes with ATC-082.
	 */
	private String page(long dealerId) {
		return this.shops.find(dealerId).isPresent() ? "/shops/" + dealerId : "/supplies";
	}

}
