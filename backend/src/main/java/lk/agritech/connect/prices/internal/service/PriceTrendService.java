package lk.agritech.connect.prices.internal.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.prices.internal.domain.PriceTrendRules;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.repository.PriceTrendQueries;
import lk.agritech.connect.prices.internal.repository.PriceTrendRow;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceTrendResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The price trend chart (ATC-049): the price history of one crop, market and price type,
 * split into one line per variety, unit and source, with the rules of
 * {@link PriceTrendRules}.
 */
@Service
@Transactional(readOnly = true)
public class PriceTrendService {

	private final PriceTrendQueries queries;

	public PriceTrendService(PriceTrendQueries queries) {
		this.queries = queries;
	}

	/**
	 * The price history for the chart.
	 * <p>
	 * The chart ends at the newest report on or before {@code to}. It starts at
	 * {@code from}, or {@link PriceTrendRules#DEFAULT_DAYS} days earlier when
	 * {@code from} is empty, and never covers more than
	 * {@link PriceTrendRules#MAXIMUM_DAYS} days. Ending at the newest report (not today)
	 * means an older history still shows.
	 * @param from first report date, or {@code null}
	 * @param to last report date, or {@code null} for the newest report
	 * @throws ApiException {@code BAD_REQUEST} when the date range ends before it starts
	 */
	public PriceTrendResponse trend(int cropId, int marketId, PriceType priceType, LocalDate from, LocalDate to) {
		if (from != null && to != null && from.isAfter(to)) {
			throw new ApiException(ErrorCode.BAD_REQUEST, ReferencePriceService.DATES_BACKWARDS);
		}
		LocalDate end = this.queries.findNewestReportDate(cropId, marketId, priceType, to);
		if (end == null || (from != null && end.isBefore(from))) {
			return new PriceTrendResponse(null, null, PriceTrendRules.MINIMUM_POINTS, List.of());
		}
		LocalDate start = (from != null) ? from : end.minusDays(PriceTrendRules.DEFAULT_DAYS - 1L);
		LocalDate earliest = end.minusDays(PriceTrendRules.MAXIMUM_DAYS - 1L);
		if (start.isBefore(earliest)) {
			start = earliest;
		}
		List<PriceTrendRow> rows = this.queries.findPoints(cropId, marketId, priceType, start, end);
		return new PriceTrendResponse(start, end, PriceTrendRules.MINIMUM_POINTS, toSeries(rows));
	}

	/**
	 * Splits the rows into lines. The rows come ordered by line and then by date, so each
	 * line is already oldest first.
	 */
	static List<PriceTrendResponse.Series> toSeries(List<PriceTrendRow> rows) {
		Map<SeriesKey, List<PriceTrendRow>> lines = new LinkedHashMap<>();
		for (PriceTrendRow row : rows) {
			lines.computeIfAbsent(SeriesKey.of(row), (key) -> new ArrayList<>()).add(row);
		}
		return lines.values()
			.stream()
			.map(PriceTrendService::toLine)
			// The fullest line first, so the screen can show it without asking
			.sorted(Comparator.comparingLong(PriceTrendService::pricedPoints).reversed())
			.toList();
	}

	private static PriceTrendResponse.Series toLine(List<PriceTrendRow> rows) {
		PriceTrendRow first = rows.get(0);
		int maxDays = PriceTrendRules.maxDaysBetweenReports(first.sourceUpdateFrequency());
		List<PriceTrendResponse.Point> points = new ArrayList<>(rows.size());
		LocalDate previous = null;
		for (PriceTrendRow row : rows) {
			boolean afterGap = previous != null && ChronoUnit.DAYS.between(previous, row.reportDate()) > maxDays;
			points.add(new PriceTrendResponse.Point(row.reportDate(), row.priceMinLkr(), row.priceMaxLkr(),
					row.priceAvgLkr(), afterGap));
			previous = row.reportDate();
		}
		long priced = points.stream().filter((point) -> point.priceAvgLkr() != null).count();
		return new PriceTrendResponse.Series(first.varietyName(),
				new MarketPriceResponse.Unit(first.unitCode(), first.unitNameEn(), first.unitNameSi(),
						first.unitNameTa()),
				new MarketPriceResponse.Source(first.sourceCode(), first.sourceName(), first.sourceUpdateFrequency()),
				priced >= PriceTrendRules.MINIMUM_POINTS, points);
	}

	private static long pricedPoints(PriceTrendResponse.Series series) {
		return series.points().stream().filter((point) -> point.priceAvgLkr() != null).count();
	}

	/** What makes one line: prices of different varieties, units or sources never mix. */
	private record SeriesKey(String varietyName, String unitCode, String sourceCode) {

		static SeriesKey of(PriceTrendRow row) {
			return new SeriesKey(row.varietyName(), row.unitCode(), row.sourceCode());
		}

	}

}
