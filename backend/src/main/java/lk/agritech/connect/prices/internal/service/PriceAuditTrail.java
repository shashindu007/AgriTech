package lk.agritech.connect.prices.internal.service;

import lk.agritech.connect.prices.internal.domain.PriceCorrection;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.stereotype.Component;

/**
 * The one place where the prices module records changes for the audit history (ATC-097).
 * The rules say every price correction is written to {@code audit_logs}
 * (docs/rules/backend.md).
 */
@Component
public class PriceAuditTrail {

	/** Audit action name for a corrected reference price. */
	public static final String PRICE_CORRECTED = "PRICE_CORRECTED";

	private final AuditLog audit;

	PriceAuditTrail(AuditLog audit) {
		this.audit = audit;
	}

	/** Records one correction. Must be called inside the transaction that saves it. */
	public void priceCorrected(PriceCorrection correction) {
		this.audit.record(new AuditEntry(correction.correctedBy(), PRICE_CORRECTED, "market_prices",
				correction.priceId(), correction.reason(), correction.before(), correction.after()));
	}

}
