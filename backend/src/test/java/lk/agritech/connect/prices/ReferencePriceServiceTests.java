package lk.agritech.connect.prices;

import static org.assertj.core.api.Assertions.assertThat;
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

import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;
import lk.agritech.connect.prices.internal.repository.MarketPriceQueries;
import lk.agritech.connect.prices.internal.repository.MarketPriceRow;
import lk.agritech.connect.prices.internal.service.ReferencePriceService;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceListResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The price list service on its own, without Spring or a database: the database part is
 * replaced by a Mockito mock.
 */
class ReferencePriceServiceTests {

	private static final Instant SAVED_AT = Instant.parse("2026-11-10T04:30:00Z");

	private MarketPriceQueries queries;

	private ReferencePriceService service;

	@BeforeEach
	void createService() {
		this.queries = mock(MarketPriceQueries.class);
		this.service = new ReferencePriceService(this.queries);
	}

	@Test
	void copiesEveryFieldOfARowIntoTheResponse() {
		given(this.queries.count()).willReturn(1L);
		given(this.queries.findPage(20, 0)).willReturn(List.of(beansRow()));

		MarketPriceResponse price = this.service.list(0, 20).items().get(0);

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
		given(this.queries.count()).willReturn(1L);
		given(this.queries.findPage(20, 0)).willReturn(List.of(onlyAverage));

		MarketPriceResponse price = this.service.list(0, 20).items().get(0);

		assertThat(price.varietyName()).isNull();
		assertThat(price.priceMinLkr()).isNull();
		assertThat(price.priceMaxLkr()).isNull();
		assertThat(price.priceAvgLkr()).isEqualByComparingTo("420.00");
		assertThat(price.source().updateFrequency()).isNull();
	}

	@Test
	void asksForTheRightRowsOfTheRequestedPage() {
		given(this.queries.count()).willReturn(45L);
		given(this.queries.findPage(20, 40)).willReturn(List.of(beansRow()));

		PriceListResponse list = this.service.list(2, 20);

		assertThat(list.page()).isEqualTo(2);
		assertThat(list.size()).isEqualTo(20);
		assertThat(list.totalItems()).isEqualTo(45);
		assertThat(list.totalPages()).isEqualTo(3);
		assertThat(list.items()).hasSize(1);
	}

	@Test
	void anEmptyListHasNoPagesAndSkipsTheRowQuery() {
		given(this.queries.count()).willReturn(0L);

		PriceListResponse list = this.service.list(0, 20);

		assertThat(list.items()).isEmpty();
		assertThat(list.totalItems()).isZero();
		assertThat(list.totalPages()).isZero();
		then(this.queries).should(never()).findPage(anyInt(), anyLong());
	}

	private static MarketPriceRow beansRow() {
		return new MarketPriceRow(7, 3, "Beans", "බෝංචි", null, "Green", 2, "Dambulla DEC", (short) 5,
				PriceType.WHOLESALE, "KG", "Kilogram", "කිලෝග්‍රෑම්", null, new BigDecimal("360.00"),
				new BigDecimal("400.00"), new BigDecimal("380.00"), LocalDate.of(2026, 11, 10), "HARTI", "HARTI report",
				UpdateFrequency.DAILY, SAVED_AT);
	}

}
