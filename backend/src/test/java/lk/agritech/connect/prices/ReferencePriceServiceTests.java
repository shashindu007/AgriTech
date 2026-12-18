package lk.agritech.connect.prices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.prices.internal.domain.PriceFilter;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;
import lk.agritech.connect.prices.internal.repository.MarketPriceQueries;
import lk.agritech.connect.prices.internal.repository.MarketPriceQueries.PriceListSummary;
import lk.agritech.connect.prices.internal.repository.MarketPriceRow;
import lk.agritech.connect.prices.internal.service.ReferencePriceService;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceFilterOptionsResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceListResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The price list service on its own, without Spring or a database: the database part is
 * replaced by a Mockito mock.
 */
class ReferencePriceServiceTests {

	private static final Instant SAVED_AT = Instant.parse("2026-11-10T04:30:00Z");

	private static final LocalDate NOV_1 = LocalDate.of(2026, 11, 1);

	private static final LocalDate NOV_25 = LocalDate.of(2026, 11, 25);

	private MarketPriceQueries queries;

	private ReferencePriceService service;

	@BeforeEach
	void createService() {
		this.queries = mock(MarketPriceQueries.class);
		this.service = new ReferencePriceService(this.queries);
	}

	@Test
	void copiesEveryFieldOfARowIntoTheResponse() {
		given(this.queries.summary(PriceFilter.NONE)).willReturn(summary(1));
		given(this.queries.findPage(PriceFilter.NONE, 20, 0)).willReturn(List.of(beansRow()));

		MarketPriceResponse price = this.service.list(PriceFilter.NONE, 0, 20).items().get(0);

		assertThat(price.id()).isEqualTo(7L);
		assertThat(price.crop()).isEqualTo(new MarketPriceResponse.Crop(3, "Beans", "බෝංචි", null));
		assertThat(price.varietyName()).isEqualTo("Green");
		assertThat(price.market()).isEqualTo(new MarketPriceResponse.Market(2, "Dambulla DEC", (short) 5));
		assertThat(price.priceType()).isEqualTo(PriceType.WHOLESALE);
		assertThat(price.unit()).isEqualTo(new MarketPriceResponse.Unit("KG", "Kilogram", "කිලෝග්‍රෑම්", null));
		assertThat(price.priceMinLkr()).isEqualByComparingTo("360.00");
		assertThat(price.priceMaxLkr()).isEqualByComparingTo("400.00");
		assertThat(price.priceAvgLkr()).isEqualByComparingTo("380.00");
		assertThat(price.reportDate()).isEqualTo(LocalDate.of(2026, 11, 10));
		assertThat(price.source())
			.isEqualTo(new MarketPriceResponse.Source("HARTI", "HARTI report", UpdateFrequency.DAILY));
		assertThat(price.updatedAt()).isEqualTo(SAVED_AT);
	}

	@Test
	void keepsMissingVarietyPricesAndFrequencyEmpty() {
		MarketPriceRow onlyAverage = new MarketPriceRow(8, 3, "Beans", null, null, null, 2, "Dambulla DEC", (short) 5,
				PriceType.RETAIL, "KG", "Kilogram", null, null, null, null, new BigDecimal("420.00"),
				LocalDate.of(2026, 11, 9), "ADMIN_MANUAL", "Admin report", null, SAVED_AT);
		given(this.queries.summary(PriceFilter.NONE)).willReturn(summary(1));
		given(this.queries.findPage(PriceFilter.NONE, 20, 0)).willReturn(List.of(onlyAverage));

		MarketPriceResponse price = this.service.list(PriceFilter.NONE, 0, 20).items().get(0);

		assertThat(price.varietyName()).isNull();
		assertThat(price.priceMinLkr()).isNull();
		assertThat(price.priceMaxLkr()).isNull();
		assertThat(price.priceAvgLkr()).isEqualByComparingTo("420.00");
		assertThat(price.source().updateFrequency()).isNull();
	}

	@Test
	void asksForTheRightRowsOfTheRequestedPage() {
		given(this.queries.summary(PriceFilter.NONE)).willReturn(summary(45));
		given(this.queries.findPage(PriceFilter.NONE, 20, 40)).willReturn(List.of(beansRow()));

		PriceListResponse list = this.service.list(PriceFilter.NONE, 2, 20);

		assertThat(list.page()).isEqualTo(2);
		assertThat(list.size()).isEqualTo(20);
		assertThat(list.totalItems()).isEqualTo(45);
		assertThat(list.totalPages()).isEqualTo(3);
		assertThat(list.items()).hasSize(1);
	}

	@Test
	void anEmptyListHasNoPagesAndSkipsTheRowQuery() {
		given(this.queries.summary(PriceFilter.NONE)).willReturn(summary(0));

		PriceListResponse list = this.service.list(PriceFilter.NONE, 0, 20);

		assertThat(list.items()).isEmpty();
		assertThat(list.totalItems()).isZero();
		assertThat(list.totalPages()).isZero();
		assertThat(list.lastUpdatedAt()).isNull();
		then(this.queries).should(never()).findPage(any(), anyInt(), anyLong());
	}

	@Test
	void usesTheSameFilterForTheCountAndTheRows() {
		PriceFilter beansInNovember = new PriceFilter(3, 2, PriceType.WHOLESALE, NOV_1, NOV_25);
		given(this.queries.summary(beansInNovember)).willReturn(summary(1));
		given(this.queries.findPage(beansInNovember, 20, 0)).willReturn(List.of(beansRow()));

		PriceListResponse list = this.service.list(beansInNovember, 0, 20);

		assertThat(list.totalItems()).isEqualTo(1);
		assertThat(list.items()).hasSize(1);
		then(this.queries).should().summary(beansInNovember);
		then(this.queries).should().findPage(beansInNovember, 20, 0);
	}

	@Test
	void rejectsADateRangeThatEndsBeforeItStartsWithoutAskingTheDatabase() {
		PriceFilter backwards = new PriceFilter(null, null, null, NOV_25, NOV_1);

		assertThatExceptionOfType(ApiException.class).isThrownBy(() -> this.service.list(backwards, 0, 20))
			.satisfies((ex) -> assertThat(ex.code()).isEqualTo(ErrorCode.BAD_REQUEST))
			.withMessage("The 'from' date must be on or before the 'to' date.");
		then(this.queries).shouldHaveNoInteractions();
	}

	@Test
	void allowsARangeOfOneDay() {
		PriceFilter oneDay = new PriceFilter(null, null, null, NOV_25, NOV_25);
		given(this.queries.summary(oneDay)).willReturn(summary(0));

		assertThat(this.service.list(oneDay, 0, 20).items()).isEmpty();
	}

	@Test
	void filterOptionsListTheCropsAndMarketsThatHavePrices() {
		given(this.queries.findFilterCrops())
			.willReturn(List.of(new MarketPriceQueries.CropOption(3, "Beans", "බෝංචි", null)));
		given(this.queries.findFilterMarkets())
			.willReturn(List.of(new MarketPriceQueries.MarketOption(2, "Dambulla DEC", (short) 5)));

		PriceFilterOptionsResponse options = this.service.filterOptions();

		assertThat(options.crops()).containsExactly(new MarketPriceResponse.Crop(3, "Beans", "බෝංචි", null));
		assertThat(options.markets()).containsExactly(new MarketPriceResponse.Market(2, "Dambulla DEC", (short) 5));
	}

	@Test
	void saysWhenTheListWasLastUpdated() {
		Instant newest = Instant.parse("2026-11-25T05:00:00Z");
		given(this.queries.summary(PriceFilter.NONE)).willReturn(new PriceListSummary(45, newest));
		given(this.queries.findPage(PriceFilter.NONE, 20, 0)).willReturn(List.of(beansRow()));

		// The newest save of the whole list, not of the rows on this page
		assertThat(this.service.list(PriceFilter.NONE, 0, 20).lastUpdatedAt()).isEqualTo(newest);
	}

	/** {@code total} matching prices; the newest was saved at {@link #SAVED_AT} */
	private static PriceListSummary summary(long total) {
		return new PriceListSummary(total, (total == 0) ? null : SAVED_AT);
	}

	private static MarketPriceRow beansRow() {
		return new MarketPriceRow(7, 3, "Beans", "බෝංචි", null, "Green", 2, "Dambulla DEC", (short) 5,
				PriceType.WHOLESALE, "KG", "Kilogram", "කිලෝග්‍රෑම්", null, new BigDecimal("360.00"),
				new BigDecimal("400.00"), new BigDecimal("380.00"), LocalDate.of(2026, 11, 10), "HARTI", "HARTI report",
				UpdateFrequency.DAILY, SAVED_AT);
	}

}
