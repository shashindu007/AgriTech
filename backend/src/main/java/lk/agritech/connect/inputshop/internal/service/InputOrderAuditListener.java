package lk.agritech.connect.inputshop.internal.service;

import java.util.HashMap;
import java.util.Map;

import lk.agritech.connect.inputshop.internal.domain.InputOrder;
import lk.agritech.connect.inputshop.internal.domain.InputOrderKind;
import lk.agritech.connect.inputshop.internal.domain.InputOrderPlaced;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatusChanged;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Writes new orders (ATC-082) and every new status (ATC-083) to the audit history. */
@Component
class InputOrderAuditListener {

	/** Never rename them: old rows keep the old name. */
	static final String INPUT_ORDER_PLACED = "INPUT_ORDER_PLACED";

	static final String INPUT_ORDER_STATUS_CHANGED = "INPUT_ORDER_STATUS_CHANGED";

	private final AuditLog audit;

	InputOrderAuditListener(AuditLog audit) {
		this.audit = audit;
	}

	/** The message is not copied: it may hold a phone number. */
	@EventListener
	void on(InputOrderPlaced event) {
		InputOrder order = event.order();
		Map<String, Object> after = new HashMap<>();
		after.put("kind", order.kind());
		after.put("status", order.status());
		after.put("productId", event.productId());
		if (order.kind() == InputOrderKind.ORDER) {
			after.put("quantity", event.quantity());
			after.put("totalLkr", event.total());
		}
		this.audit.record(
				new AuditEntry(order.farmerId(), INPUT_ORDER_PLACED, "input_orders", order.id(), null, null, after));
	}

	@EventListener
	void on(InputOrderStatusChanged event) {
		InputOrder before = event.before();
		this.audit.record(new AuditEntry(before.dealerId(), INPUT_ORDER_STATUS_CHANGED, "input_orders", before.id(),
				event.reason(), Map.of("status", before.status()), Map.of("status", event.status())));
	}

}
