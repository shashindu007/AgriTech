package lk.agritech.connect.prices.internal.service;

import lk.agritech.connect.prices.internal.domain.PriceCorrection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;

/**
 * The one place where the prices module records changes for the audit history.
 * <p>
 * The rules say every price correction is written to {@code audit_logs} (who, when,
 * before, after; docs/rules/backend.md). That table and the shared audit service come
 * with ATC-097 and do not exist yet, so for now each correction is written to the
 * application log as one structured line, with the same values.
 * <p>
 * <b>When ATC-097 is merged</b>, only the body of {@link #priceCorrected} changes: call
 * the shared audit service with the same values, inside the same transaction (it runs
 * inside {@code PriceCorrectionService.correct}, so a failed audit write also undoes the
 * correction). Callers and tests of the correction stay the same.
 */
@Component
public class PriceAuditTrail {

	/** A logger of its own, so the audit lines are easy to find and keep. */
	private static final Logger log = LoggerFactory.getLogger("audit.prices");

	/**
	 * Audit action name for a corrected reference price. Keep it when moving to ATC-097.
	 */
	public static final String PRICE_CORRECTED = "PRICE_CORRECTED";

	/** Records one correction. Must be called inside the transaction that saves it. */
	public void priceCorrected(PriceCorrection correction) {
		log.atInfo()
			.addKeyValue("action", PRICE_CORRECTED)
			.addKeyValue("entity", "market_prices")
			.addKeyValue("entityId", correction.priceId())
			.addKeyValue("actorId", correction.correctedBy())
			.addKeyValue("at", correction.correctedAt())
			.addKeyValue("reason", correction.reason())
			.addKeyValue("before", correction.before())
			.addKeyValue("after", correction.after())
			.log("Reference price {} corrected by user {}", correction.priceId(), correction.correctedBy());
	}

}
