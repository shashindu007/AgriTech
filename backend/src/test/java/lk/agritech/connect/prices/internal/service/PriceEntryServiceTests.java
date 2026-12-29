package lk.agritech.connect.prices.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.prices.events.PricesSaved;
import lk.agritech.connect.prices.internal.domain.ImportMethod;
import lk.agritech.connect.prices.internal.domain.ImportStatus;
import lk.agritech.connect.prices.internal.domain.PriceImportRules;
import lk.agritech.connect.prices.internal.domain.PriceLookup;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.repository.MarketPriceQueries;
import lk.agritech.connect.prices.internal.repository.MarketPriceRow;
import lk.agritech.connect.prices.internal.repository.PriceImportQueries;
import lk.agritech.connect.prices.internal.web.dto.CreatePriceRequest;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * One typed price (ATC-051) without a database: the date check, how row problems become
 * form fields, and two admins saving the same price at once. Made-up prices only
 * (docs/rules/README.md).
 */
class PriceEntryServiceTests {

	private static final short HARTI = 1;

	/** Sri Lanka date of "now" in these tests. */
	private static final LocalDate TODAY = LocalDate.of(2026, 11, 25);

	private static final PriceLookup.Unit KG = new PriceLookup.Unit((short) 5, "KG", "WEIGHT");

	private final PriceImportQueries importQueries = mock();

	private final MarketPriceQueries priceQueries = mock();

	private final ApplicationEventPublisher events = mock();

	private PriceEntryService service;

	@BeforeEach
	void setUp() {
		// 20:00 UTC on 24 Nov is already 01:30 on 25 Nov in Sri Lanka
		Clock clock = Clock.fixed(Instant.parse("2026-11-24T20:00:00Z"), PriceImportService.SRI_LANKA);
		this.service = new PriceEntryService(this.importQueries, this.priceQueries, this.events, clock);
		when(this.importQueries.findSourceId("HARTI")).thenReturn(Optional.of(HARTI));
		when(this.importQueries.loadLookup(eq(HARTI), any())).thenReturn(
				new PriceLookup(Map.of("beans", 3), Map.of(), Map.of("dambulla dec", 2), Map.of("kg", KG), Set.of()));
		when(this.importQueries.startImport(anyShort(), any(), any(), any())).thenReturn(42L);
	}

	@Test
	void savesAManualImportAndReturnsTheSavedPrice() {
		when(this.importQueries.insertPrice(any(), anyLong(), anyShort(), any())).thenReturn(Optional.of(9L));
		when(this.priceQueries.findById(9L)).thenReturn(Optional.of(savedRow(9L)));

		// Today in Sri Lanka is not the future, although it is still yesterday in UTC
		MarketPriceResponse response = this.service.addPrice(request(TODAY, new BigDecimal("380")), 7L);

		assertThat(response.id()).isEqualTo(9L);
		verify(this.importQueries).startImport(HARTI, TODAY, ImportMethod.MANUAL, 7L);
		verify(this.importQueries).finishImport(42L, ImportStatus.SUCCEEDED, 1, 0, null);
		verify(this.events).publishEvent(new PricesSaved(42L));
	}

	@Test
	void aReportDateInTheFutureIsAFieldError() {
		assertThatExceptionOfType(InvalidInputException.class)
			.isThrownBy(() -> this.service.addPrice(request(TODAY.plusDays(1), new BigDecimal("380")), 7L))
			.satisfies((ex) -> assertThat(ex.errors())
				.containsExactly(new InvalidField("reportDate", PriceImportService.FUTURE_DATE)));
		verify(this.importQueries, never()).startImport(anyShort(), any(), any(), any());
	}

	@Test
	void noPriceAtAllIsPutOnThePrices() {
		assertThatExceptionOfType(InvalidInputException.class)
			.isThrownBy(() -> this.service.addPrice(request(TODAY, null), 7L))
			.satisfies((ex) -> assertThat(ex.errors()).extracting(InvalidField::field)
				.containsExactly(PriceEntryService.WHOLE_ROW_FIELD));
	}

	@Test
	void aPriceSavedByAnotherAdminAMomentAgoIsAConflict() {
		when(this.importQueries.insertPrice(any(), anyLong(), anyShort(), any())).thenReturn(Optional.empty());

		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.addPrice(request(TODAY, new BigDecimal("380")), 7L));
		verify(this.importQueries, never()).finishImport(anyLong(), any(), any(Integer.class), any(Integer.class),
				any());
		verifyNoInteractions(this.events);
	}

	@Test
	void everyColumnHasAFormField() {
		assertThat(PriceEntryService.FIELDS.keySet()).containsExactlyInAnyOrderElementsOf(PriceImportRules.COLUMNS);
	}

	private static CreatePriceRequest request(LocalDate reportDate, BigDecimal average) {
		return new CreatePriceRequest(" harti ", reportDate, "Beans", null, "Dambulla DEC", PriceType.WHOLESALE, "KG",
				null, null, average);
	}

	private static MarketPriceRow savedRow(long id) {
		return new MarketPriceRow(id, 3, "Beans", "Beans (si)", "Beans (ta)", null, 2, "Dambulla DEC", (short) 1,
				PriceType.WHOLESALE, "KG", "Kilogram", "Kilogram (si)", "Kilogram (ta)", null, null,
				new BigDecimal("380"), TODAY, "HARTI", "HARTI", null, Instant.parse("2026-11-24T20:00:00Z"));
	}

}
