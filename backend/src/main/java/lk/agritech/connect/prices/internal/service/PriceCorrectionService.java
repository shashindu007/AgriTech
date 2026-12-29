package lk.agritech.connect.prices.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import lk.agritech.connect.prices.events.PriceCorrected;
import lk.agritech.connect.prices.internal.domain.PriceCorrection;
import lk.agritech.connect.prices.internal.domain.PriceImportRules;
import lk.agritech.connect.prices.internal.domain.PriceLookup;
import lk.agritech.connect.prices.internal.repository.MarketPriceQueries;
import lk.agritech.connect.prices.internal.repository.PriceCorrectionQueries;
import lk.agritech.connect.prices.internal.web.dto.CorrectPriceRequest;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An admin corrects a saved reference price (ATC-051), for example a price typed as 3800
 * instead of 380. The new prices get the same checks as a line in a price file, and every
 * correction is recorded for the audit history ({@link PriceAuditTrail}).
 */
@Service
public class PriceCorrectionService {

	static final String UNKNOWN_UNIT = "No unit has this code. Use a unit code such as KG.";

	static final String AREA_UNIT = "This is an area unit. Give the price per weight, volume or piece, for example KG.";

	static final String NOTHING_CHANGED = "These are the saved values. Change a price or the unit.";

	private final PriceCorrectionQueries queries;

	private final MarketPriceQueries priceQueries;

	private final PriceAuditTrail auditTrail;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	@Autowired
	public PriceCorrectionService(PriceCorrectionQueries queries, MarketPriceQueries priceQueries,
			PriceAuditTrail auditTrail, ApplicationEventPublisher events) {
		this(queries, priceQueries, auditTrail, events, Clock.systemUTC());
	}

	PriceCorrectionService(PriceCorrectionQueries queries, MarketPriceQueries priceQueries, PriceAuditTrail auditTrail,
			ApplicationEventPublisher events, Clock clock) {
		this.queries = queries;
		this.priceQueries = priceQueries;
		this.auditTrail = auditTrail;
		this.events = events;
		this.clock = clock;
	}

	/**
	 * Checks and saves the corrected values, and records the correction. The audit record
	 * is written in the same transaction, so a correction is never saved without it.
	 * @param correctedBy the ID of the admin
	 * @return the corrected price, as the price list shows it
	 * @throws NotFoundException when there is no such price (404)
	 * @throws InvalidInputException when a value breaks a rule or nothing changed (400)
	 */
	@Transactional
	public MarketPriceResponse correct(long priceId, CorrectPriceRequest request, long correctedBy) {
		PriceCorrection.Values before = this.queries.lockValues(priceId)
			.orElseThrow(() -> new NotFoundException("Price"));

		PriceLookup.Unit unit = this.queries.findUnit(request.unit(), before.unitCode())
			.orElseThrow(() -> invalid("unit", UNKNOWN_UNIT));
		if (!unit.usableForPrices()) {
			throw invalid("unit", AREA_UNIT);
		}
		PriceImportRules.CheckedPrices prices = PriceImportRules.checkPrices(text(request.priceMin()),
				text(request.priceMax()), text(request.priceAvg()));
		if (!prices.errors().isEmpty()) {
			throw new InvalidInputException(prices.errors()
				.stream()
				.map((error) -> new InvalidField((error.column() != null) ? PriceEntryService.FIELDS.get(error.column())
						: PriceEntryService.WHOLE_ROW_FIELD, error.message()))
				.toList());
		}

		PriceCorrection.Values after = new PriceCorrection.Values(unit.code(), prices.min(), prices.max(),
				prices.avg());
		if (after.sameAs(before)) {
			throw invalid(PriceEntryService.WHOLE_ROW_FIELD, NOTHING_CHANGED);
		}

		this.queries.update(priceId, unit.id(), prices.min(), prices.max(), prices.avg());
		this.auditTrail.priceCorrected(new PriceCorrection(priceId, correctedBy, Instant.now(this.clock),
				request.reason().strip(), before, after));
		this.events.publishEvent(new PriceCorrected(priceId));
		return this.priceQueries.findById(priceId)
			.map(ReferencePriceService::toResponse)
			.orElseThrow(() -> new IllegalStateException("Price " + priceId + " was corrected but cannot be read"));
	}

	/** {@code toPlainString}, so 1000 is never written as {@code 1E+3}. */
	private static String text(BigDecimal value) {
		return (value != null) ? value.toPlainString() : "";
	}

	private static InvalidInputException invalid(String field, String message) {
		return new InvalidInputException(List.of(new InvalidField(field, message)));
	}

}
