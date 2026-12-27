package lk.agritech.connect.finance.internal.service;

import lk.agritech.connect.marketplace.events.OrderCompleted;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Adds a completed sale to the farmer's income (ATC-072). It runs after the order is
 * saved, in its own transaction, so a problem here never stops the sale. Spring Modulith
 * keeps the event until this has worked, and sends it again when the server restarts.
 */
@Component
class SaleIncomeListener {

	private final IncomeService income;

	SaleIncomeListener(IncomeService income) {
		this.income = income;
	}

	@ApplicationModuleListener
	void on(OrderCompleted event) {
		this.income.recordSale(event.farmerId(), event.orderId(), event.harvestId(), event.cropCycleId(),
				event.totalAmount(), event.completedAt());
	}

}
