package lk.agritech.connect.prices.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.prices.internal.repository.PriceAlertQueries;
import lk.agritech.connect.prices.internal.repository.PriceAlertQueries.AlertMatch;
import lk.agritech.connect.shared.masterdata.TranslatedNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tells farmers when a new reference price reaches the target of their alert (ATC-052).
 * <p>
 * Each alert has its own transaction: it is switched off and the notification is saved,
 * or neither. So one that fails takes nothing else back.
 */
@Service
public class PriceAlertCheckService {

	/**
	 * An older report says nothing about today's price. The price list marks a daily
	 * source as old after the same time.
	 */
	static final int MAX_REPORT_AGE_DAYS = 7;

	private static final Logger log = LoggerFactory.getLogger(PriceAlertCheckService.class);

	private final PriceAlertQueries alerts;

	private final NotificationsApi notifications;

	private final TransactionTemplate ownTransaction;

	private final Clock clock;

	@Autowired
	public PriceAlertCheckService(PriceAlertQueries alerts, NotificationsApi notifications,
			PlatformTransactionManager transactionManager) {
		this(alerts, notifications, transactionManager, Clock.system(PriceImportService.SRI_LANKA));
	}

	PriceAlertCheckService(PriceAlertQueries alerts, NotificationsApi notifications,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.alerts = alerts;
		this.notifications = notifications;
		this.ownTransaction = new TransactionTemplate(transactionManager);
		this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		this.clock = clock;
	}

	/**
	 * Compares the new prices of an import with the alerts. Safe to run again: an alert
	 * that was reached is off, so it is told once.
	 * @throws IllegalStateException at the end, when an alert failed: the event then
	 * stays open and is sent again when the server restarts
	 */
	public void checkImport(long importId) {
		tellAll(this.alerts.findMatchesOfImport(importId, oldestReport()));
	}

	/**
	 * Compares one corrected price with the alerts, like {@link #checkImport}. A message
	 * about the wrong price from before is not taken back.
	 */
	public void checkPrice(long priceId) {
		tellAll(this.alerts.findMatchesOfPrice(priceId, oldestReport()));
	}

	private LocalDate oldestReport() {
		return LocalDate.now(this.clock).minusDays(MAX_REPORT_AGE_DAYS);
	}

	private void tellAll(List<AlertMatch> matches) {
		int failed = 0;
		for (Reached reached : bestOfEachAlert(matches)) {
			try {
				this.ownTransaction.executeWithoutResult((status) -> tell(reached));
			}
			catch (RuntimeException ex) {
				log.warn("Price alert {} could not be sent", reached.match().alertId(), ex);
				failed++;
			}
		}
		if (failed > 0) {
			throw new IllegalStateException(failed + " price alerts could not be sent");
		}
	}

	/** Nothing is sent when the farmer removed the alert or another check was first. */
	private void tell(Reached reached) {
		Optional<Instant> reachedAt = this.alerts.switchOff(reached.match().alertId());
		reachedAt.ifPresent((time) -> this.notifications.send(toNotification(reached, time)));
	}

	/** An alert for any market can be reached in five markets, and is told once. */
	private static Collection<Reached> bestOfEachAlert(List<AlertMatch> matches) {
		Map<Long, Reached> best = new LinkedHashMap<>();
		for (AlertMatch match : matches) {
			match.target()
				.reachedBy(match.reported())
				.ifPresent((price) -> best.merge(match.alertId(), new Reached(match, price), Reached::better));
		}
		return best.values();
	}

	private static NewNotification toNotification(Reached reached, Instant time) {
		AlertMatch match = reached.match();
		Map<String, String> params = new HashMap<>();
		putNames(params, "crop", match.crop());
		putIfKnown(params, "variety", match.variety());
		putNames(params, "unit", match.unit());
		params.put("market", match.marketName());
		params.put("direction", match.target().direction().name());
		params.put("target", match.target().price().toPlainString());
		params.put("price", reached.price().toPlainString());
		params.put("reportDate", match.reportDate().toString());
		// With the time, so an alert that is switched on again can send another one
		return new NewNotification(match.userId(), NotificationType.PRICE_ALERT, params,
				"/prices/alerts?alert=" + match.alertId(), "price-alert:" + match.alertId() + ":" + time);
	}

	private static void putNames(Map<String, String> params, String what, TranslatedNames names) {
		putIfKnown(params, what + "En", names.nameEn());
		putIfKnown(params, what + "Si", names.nameSi());
		putIfKnown(params, what + "Ta", names.nameTa());
	}

	private static void putIfKnown(Map<String, String> params, String name, String value) {
		if (value != null) {
			params.put(name, value);
		}
	}

	/** An alert and the price that reaches it. */
	private record Reached(AlertMatch match, BigDecimal price) {

		/** The one with the better price for the farmer; the first one when equal. */
		private Reached better(Reached other) {
			return this.match.target().direction().isBetter(other.price, this.price) ? other : this;
		}

	}

}
