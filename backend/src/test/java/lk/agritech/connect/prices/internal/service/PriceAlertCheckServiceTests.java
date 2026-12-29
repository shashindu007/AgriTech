package lk.agritech.connect.prices.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.prices.internal.domain.AlertDirection;
import lk.agritech.connect.prices.internal.domain.PriceTarget;
import lk.agritech.connect.prices.internal.domain.ReportedPrices;
import lk.agritech.connect.prices.internal.repository.PriceAlertQueries;
import lk.agritech.connect.prices.internal.repository.PriceAlertQueries.AlertMatch;
import lk.agritech.connect.shared.masterdata.TranslatedNames;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Telling farmers about a price that reaches their target (ATC-052), without a database.
 * Made-up crops, markets and prices only (docs/rules/README.md).
 */
class PriceAlertCheckServiceTests {

	private static final long IMPORT_ID = 42;

	private static final LocalDate REPORT_DATE = LocalDate.of(2026, 12, 28);

	/** 7 days before 29 December, which it already is in Sri Lanka. */
	private static final LocalDate OLDEST_REPORT = LocalDate.of(2026, 12, 22);

	private static final Instant REACHED_AT = Instant.parse("2026-12-28T20:00:05Z");

	private final PriceAlertQueries alerts = mock();

	private final NotificationsApi notifications = mock();

	private final PlatformTransactionManager transactions = mock();

	private PriceAlertCheckService service;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(Instant.parse("2026-12-28T20:00:00Z"), PriceImportService.SRI_LANKA);
		this.service = new PriceAlertCheckService(this.alerts, this.notifications, this.transactions, clock);
		when(this.alerts.switchOff(anyLong())).thenReturn(Optional.of(REACHED_AT));
	}

	@Test
	void anAlertForAnyMarketIsToldOnceWithTheBestPrice() {
		newPrices(match(17, AlertDirection.AT_OR_ABOVE, "Test Market A", "360.00"),
				match(17, AlertDirection.AT_OR_ABOVE, "Test Market B", "380.00"),
				match(17, AlertDirection.AT_OR_ABOVE, "Test Market C", "380.00"),
				match(17, AlertDirection.AT_OR_ABOVE, "Test Market D", "340.00"));

		this.service.checkImport(IMPORT_ID);

		NewNotification sent = onlyNotification();
		assertThat(sent.userId()).isEqualTo(4);
		assertThat(sent.type()).isEqualTo(NotificationType.PRICE_ALERT);
		assertThat(sent.link()).isEqualTo("/prices/alerts?alert=17");
		assertThat(sent.eventKey()).isEqualTo("price-alert:17:2026-12-28T20:00:05Z");
		// No Tamil names yet: they are left out
		assertThat(sent.params()).isEqualTo(Map.of("cropEn", "Test Beans", "cropSi", "Test Beans (si)", "variety",
				"Green", "unitEn", "Kilogram", "unitSi", "Kilogram (si)", "market", "Test Market B", "direction",
				"AT_OR_ABOVE", "target", "350.00", "price", "380.00", "reportDate", "2026-12-28"));
	}

	@Test
	void aFarmerWhoWaitsForALowPriceHearsTheLowestOne() {
		newPrices(match(17, AlertDirection.AT_OR_BELOW, "Test Market A", "340.00"),
				match(17, AlertDirection.AT_OR_BELOW, "Test Market B", "300.00"));

		this.service.checkImport(IMPORT_ID);

		assertThat(onlyNotification().params()).containsEntry("price", "300.00")
			.containsEntry("market", "Test Market B");
	}

	@Test
	void aPriceThatDoesNotReachTheTargetChangesNothing() {
		newPrices(match(17, AlertDirection.AT_OR_ABOVE, "Test Market A", "349.99"));

		this.service.checkImport(IMPORT_ID);

		verify(this.alerts, never()).switchOff(anyLong());
		verifyNoInteractions(this.notifications);
	}

	/** The farmer removed it, or another check was first. */
	@Test
	void anAlertThatIsOffInTheMeantimeIsNotToldAgain() {
		newPrices(match(17, AlertDirection.AT_OR_ABOVE, "Test Market A", "380.00"));
		when(this.alerts.switchOff(17)).thenReturn(Optional.empty());

		this.service.checkImport(IMPORT_ID);

		verifyNoInteractions(this.notifications);
	}

	@Test
	void oneFailureTakesNothingElseBackAndIsReportedAtTheEnd() {
		newPrices(match(17, AlertDirection.AT_OR_ABOVE, "Test Market A", "380.00"),
				match(18, AlertDirection.AT_OR_ABOVE, "Test Market A", "380.00"));
		doThrow(new IllegalStateException("test")).when(this.notifications)
			.send(argThat((sent) -> sent != null && sent.link().endsWith("=17")));

		assertThatIllegalStateException().isThrownBy(() -> this.service.checkImport(IMPORT_ID))
			.withMessage("1 price alerts could not be sent");

		verify(this.notifications).send(argThat((sent) -> sent != null && sent.link().endsWith("=18")));
		// Each alert is saved on its own, also inside the transaction of the event
		verify(this.transactions, times(2)).getTransaction(
				argThat((asked) -> asked.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
		verify(this.transactions).rollback(any());
		verify(this.transactions).commit(any());
	}

	@Test
	void aCorrectedPriceIsCheckedTheSameWay() {
		when(this.alerts.findMatchesOfPrice(9, OLDEST_REPORT))
			.thenReturn(List.of(match(17, AlertDirection.AT_OR_ABOVE, "Test Market A", "380.00")));

		this.service.checkPrice(9);

		assertThat(onlyNotification().params()).containsEntry("price", "380.00");
	}

	private void newPrices(AlertMatch... matches) {
		when(this.alerts.findMatchesOfImport(IMPORT_ID, OLDEST_REPORT)).thenReturn(List.of(matches));
	}

	private NewNotification onlyNotification() {
		ArgumentCaptor<NewNotification> sent = ArgumentCaptor.captor();
		verify(this.notifications).send(sent.capture());
		return sent.getValue();
	}

	/** An alert of farmer 4 for Rs 350, and a price with this average. */
	private static AlertMatch match(long alertId, AlertDirection direction, String market, String average) {
		return new AlertMatch(alertId, 4, new PriceTarget(direction, new BigDecimal("350.00")),
				new ReportedPrices(null, null, new BigDecimal(average)), REPORT_DATE, market,
				new TranslatedNames("Test Beans", "Test Beans (si)", null), "Green",
				new TranslatedNames("Kilogram", "Kilogram (si)", null));
	}

}
