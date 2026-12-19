package lk.agritech.connect.prices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.prices.internal.domain.PriceTrendRules;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;
import lk.agritech.connect.prices.internal.repository.PriceTrendQueries;
import lk.agritech.connect.prices.internal.repository.PriceTrendRow;
import lk.agritech.connect.prices.internal.service.PriceTrendService;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceTrendResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The trend chart rules (ATC-049) on their own, without Spring or a database: the
 * database part is replaced by a Mockito mock. Made-up prices only.
 */
class PriceTrendServiceTests {

	private static final int BEANS = 3;

	private static final int DAMBULLA = 2;

	private static final PriceType WHOLESALE = PriceType.WHOLESALE;

	private static final LocalDate NOV_10 = LocalDate.of(2026, 11, 10);

	private PriceTrendQueries queries;

	private PriceTrendService service;

	@BeforeEach
	void createService() {
		this.queries = mock(PriceTrendQueries.class);
		this.service = new PriceTrendService(this.queries);
	}

	@Test
	void noReportsGivesNoLines() {
		given(this.queries.findNewestReportDate(BEANS, DAMBULLA, WHOLESALE, null)).willReturn(null);

		PriceTrendResponse trend = this.service.trend(BEANS, DAMBULLA, WHOLESALE, null, null);

		assertThat(trend.series()).isEmpty();
		assertThat(trend.from()).isNull();
		assertThat(trend.to()).isNull();
		assertThat(trend.minimumPoints()).isEqualTo(3);
		then(this.queries).should(never()).findPoints(anyInt(), anyInt(), any(), any(), any());
	}

	@Test
	void withoutFromItShowsTheLast180DaysUpToTheNewestReport() {
		given(this.queries.findNewestReportDate(BEANS, DAMBULLA, WHOLESALE, null)).willReturn(NOV_10);

		PriceTrendResponse trend = this.service.trend(BEANS, DAMBULLA, WHOLESALE, null, null);

		LocalDate start = NOV_10.minusDays(179);
		then(this.queries).should().findPoints(BEANS, DAMBULLA, WHOLESALE, start, NOV_10);
		assertThat(trend.from()).isEqualTo(start);
		assertThat(trend.to()).isEqualTo(NOV_10);
	}

	@Test
	void theChosenFromDateIsUsed() {
		LocalDate nov1 = LocalDate.of(2026, 11, 1);
		LocalDate nov25 = LocalDate.of(2026, 11, 25);
		given(this.queries.findNewestReportDate(BEANS, DAMBULLA, WHOLESALE, nov25)).willReturn(NOV_10);

		this.service.trend(BEANS, DAMBULLA, WHOLESALE, nov1, nov25);

		// Ends at the newest report on or before "to", not at "to" itself
		then(this.queries).should().findPoints(BEANS, DAMBULLA, WHOLESALE, nov1, NOV_10);
	}

	@Test
	void neverMoreThanOneYear() {
		given(this.queries.findNewestReportDate(BEANS, DAMBULLA, WHOLESALE, null)).willReturn(NOV_10);

		PriceTrendResponse trend = this.service.trend(BEANS, DAMBULLA, WHOLESALE, LocalDate.of(2020, 1, 1), null);

		assertThat(trend.from()).isEqualTo(NOV_10.minusDays(365));
	}

	@Test
	void noReportsAfterTheChosenFromDateGivesNoLines() {
		given(this.queries.findNewestReportDate(BEANS, DAMBULLA, WHOLESALE, null)).willReturn(NOV_10);

		PriceTrendResponse trend = this.service.trend(BEANS, DAMBULLA, WHOLESALE, NOV_10.plusDays(1), null);

		assertThat(trend.series()).isEmpty();
	}

	@Test
	void datesTheWrongWayRoundAreRejected() {
		assertThatExceptionOfType(ApiException.class)
			.isThrownBy(() -> this.service.trend(BEANS, DAMBULLA, WHOLESALE, NOV_10, NOV_10.minusDays(1)))
			.satisfies((ex) -> assertThat(ex.code()).isEqualTo(ErrorCode.BAD_REQUEST));
	}

	@Test
	void enoughHistoryNeedsThreeDatesWithAnAverage() {
		List<PriceTrendResponse.Series> twoPrices = PriceTrendServiceTests
			.series(List.of(row(NOV_10, "350.00"), row(NOV_10.plusDays(1), "360.00")));
		List<PriceTrendResponse.Series> threePrices = PriceTrendServiceTests.series(
				List.of(row(NOV_10, "350.00"), row(NOV_10.plusDays(1), "360.00"), row(NOV_10.plusDays(2), "370.00")));

		assertThat(twoPrices.get(0).enoughHistory()).isFalse();
		assertThat(threePrices.get(0).enoughHistory()).isTrue();
	}

	@Test
	void aDateWithOnlyARangeDoesNotCountAndIsNotFilledIn() {
		PriceTrendRow rangeOnly = new PriceTrendRow(NOV_10.plusDays(1), null, "KG", "Kilogram", null, null, "HARTI",
				"HARTI", UpdateFrequency.DAILY, new BigDecimal("340.00"), new BigDecimal("380.00"), null);

		PriceTrendResponse.Series line = series(
				List.of(row(NOV_10, "350.00"), rangeOnly, row(NOV_10.plusDays(2), "370.00")))
			.get(0);

		assertThat(line.enoughHistory()).isFalse();
		assertThat(line.points()).hasSize(3);
		// The range stays a range: no average is made up from it
		assertThat(line.points().get(1).priceAvgLkr()).isNull();
		assertThat(line.points().get(1).priceMinLkr()).isEqualByComparingTo("340.00");
	}

	@ParameterizedTest
	@CsvSource({ "DAILY, 4", "WEEKLY, 10", "MONTHLY, 45", ", 31" })
	void aLongerWaitThanTheSourceScheduleIsAGap(UpdateFrequency frequency, int maxDays) {
		assertThat(PriceTrendRules.maxDaysBetweenReports(frequency)).isEqualTo(maxDays);

		LocalDate second = NOV_10.plusDays(maxDays);
		LocalDate third = second.plusDays(maxDays + 1L);
		List<PriceTrendRow> rows = List.of(row(NOV_10, "350.00", frequency), row(second, "360.00", frequency),
				row(third, "370.00", frequency));

		List<PriceTrendResponse.Point> points = series(rows).get(0).points();

		assertThat(points).extracting(PriceTrendResponse.Point::afterGap).containsExactly(false, false, true);
	}

	@Test
	void varietiesUnitsAndSourcesAreNeverMixedInOneLine() {
		PriceTrendRow green = new PriceTrendRow(NOV_10, "Green", "KG", "Kilogram", null, null, "HARTI", "HARTI",
				UpdateFrequency.DAILY, null, null, new BigDecimal("380.00"));
		PriceTrendRow tonne = new PriceTrendRow(NOV_10, null, "TONNE", "Tonne", null, null, "HARTI", "HARTI",
				UpdateFrequency.DAILY, null, null, new BigDecimal("350000.00"));
		PriceTrendRow report = new PriceTrendRow(NOV_10, null, "KG", "Kilogram", null, null, "ADMIN_MANUAL",
				"Verified report", null, null, null, new BigDecimal("355.00"));

		List<PriceTrendResponse.Series> lines = series(List.of(row(NOV_10, "350.00"), green, tonne, report));

		assertThat(lines).hasSize(4);
		assertThat(lines).allSatisfy((line) -> assertThat(line.points()).hasSize(1));
	}

	@Test
	void theLineWithTheMostPricesComesFirst() {
		PriceTrendRow green1 = new PriceTrendRow(NOV_10, "Green", "KG", "Kilogram", null, null, "HARTI", "HARTI",
				UpdateFrequency.DAILY, null, null, new BigDecimal("380.00"));
		PriceTrendRow green2 = new PriceTrendRow(NOV_10.plusDays(1), "Green", "KG", "Kilogram", null, null, "HARTI",
				"HARTI", UpdateFrequency.DAILY, null, null, new BigDecimal("390.00"));

		List<PriceTrendResponse.Series> lines = series(List.of(row(NOV_10, "350.00"), green1, green2));

		assertThat(lines.get(0).varietyName()).isEqualTo("Green");
		assertThat(lines.get(1).varietyName()).isNull();
	}

	@Test
	void eachLineSaysItsUnitAndSource() {
		PriceTrendResponse.Series line = series(List.of(row(NOV_10, "350.00"))).get(0);

		assertThat(line.unit()).isEqualTo(new MarketPriceResponse.Unit("KG", "Kilogram", null, null));
		assertThat(line.source()).isEqualTo(new MarketPriceResponse.Source("HARTI", "HARTI", UpdateFrequency.DAILY));
	}

	/** Runs the service with these rows as the database answer, and returns the lines. */
	private static List<PriceTrendResponse.Series> series(List<PriceTrendRow> rows) {
		PriceTrendQueries queries = mock(PriceTrendQueries.class);
		LocalDate newest = rows.get(rows.size() - 1).reportDate();
		given(queries.findNewestReportDate(BEANS, DAMBULLA, WHOLESALE, null)).willReturn(newest);
		given(queries.findPoints(anyInt(), anyInt(), any(), any(), any())).willReturn(rows);
		return new PriceTrendService(queries).trend(BEANS, DAMBULLA, WHOLESALE, null, null).series();
	}

	private static PriceTrendRow row(LocalDate date, String avg) {
		return row(date, avg, UpdateFrequency.DAILY);
	}

	private static PriceTrendRow row(LocalDate date, String avg, UpdateFrequency frequency) {
		return new PriceTrendRow(date, null, "KG", "Kilogram", null, null, "HARTI", "HARTI", frequency, null, null,
				new BigDecimal(avg));
	}

}
