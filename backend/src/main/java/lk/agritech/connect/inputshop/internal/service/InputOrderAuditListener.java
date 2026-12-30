package lk.agritech.connect.inputshop.internal.service;

import java.util.Map;

import lk.agritech.connect.inputshop.internal.domain.InputOrder;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatusChanged;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Writes every new status of an order to the audit history (ATC-083). */
@Component
class InputOrderAuditListener {

	/** Never rename it: old rows keep the old name. */
	static final String INPUT_ORDER_STATUS_CHANGED = "INPUT_ORDER_STATUS_CHANGED";

	private final AuditLog audit;

	InputOrderAuditListener(AuditLog audit) {
		this.audit = audit;
	}

	@EventListener
	void on(InputOrderStatusChanged event) {
		InputOrder before = event.before();
		this.audit.record(new AuditEntry(before.dealerId(), INPUT_ORDER_STATUS_CHANGED, "input_orders", before.id(),
				event.reason(), Map.of("status", before.status()), Map.of("status", event.status())));
	}

}
