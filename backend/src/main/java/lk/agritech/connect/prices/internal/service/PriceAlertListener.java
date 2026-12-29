package lk.agritech.connect.prices.internal.service;

import lk.agritech.connect.prices.events.PriceCorrected;
import lk.agritech.connect.prices.events.PricesSaved;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Checks the price alerts after prices were saved (ATC-052). It runs after the prices are
 * saved, in the background, so a problem here never stops an administrator. Spring
 * Modulith keeps the event until this has worked, and sends it again when the server
 * restarts.
 */
@Component
class PriceAlertListener {

	private final PriceAlertCheckService check;

	PriceAlertListener(PriceAlertCheckService check) {
		this.check = check;
	}

	@ApplicationModuleListener
	void on(PricesSaved event) {
		this.check.checkImport(event.importId());
	}

	@ApplicationModuleListener
	void on(PriceCorrected event) {
		this.check.checkPrice(event.priceId());
	}

}
