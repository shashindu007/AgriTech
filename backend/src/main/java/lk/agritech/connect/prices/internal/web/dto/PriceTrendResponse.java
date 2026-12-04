package lk.agritech.connect.prices.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The price history of one crop, market and price type, for the trend chart (ATC-049).
 * Each line of the chart is one {@link Series}: prices of different varieties, units or
 * sources are never mixed in one line.
 */
@Schema(description = "Reference price history for a chart. Prices are only the ones reported: "
		+ "missing periods are never filled in.")
public record PriceTrendResponse(
		@Schema(description = "First report date the chart covers. Empty when there are no reports.") LocalDate from,
		@Schema(description = "Last report date the chart covers. Empty when there are no reports.") LocalDate to,
		@Schema(description = "Report dates with an average price that a line needs before it is drawn.") int minimumPoints,
		@Schema(description = "One line per variety, unit and source. The line with the most prices comes first.") List<Series> series) {

	/**
	 * One line of the chart. Named in the API docs, so it never clashes with another
	 * "Series".
	 */
	@Schema(name = "PriceTrendSeries")
	public record Series(@Schema(description = "Empty when the report gives no variety.") String varietyName,
			MarketPriceResponse.Unit unit, MarketPriceResponse.Source source,
			@Schema(description = "True when the line has at least minimumPoints report dates with an average price. "
					+ "Draw the chart only then.") boolean enoughHistory,
			@Schema(description = "Oldest report first.") List<Point> points) {

	}

	/**
	 * One reported price. Named in the API docs, so it never clashes with a map "Point".
	 */
	@Schema(name = "PriceTrendPoint")
	public record Point(LocalDate reportDate, @Schema(
			description = "Lowest price in rupees, empty when the report does not give it.") BigDecimal priceMinLkr,
			@Schema(description = "Highest price in rupees, empty when the report does not give it.") BigDecimal priceMaxLkr,
			@Schema(description = "Average price in rupees, empty when the report does not give it. "
					+ "The chart draws this value.") BigDecimal priceAvgLkr,
			@Schema(description = "True when reports are missing before this one for longer than the source's "
					+ "schedule allows: break the line here.") boolean afterGap) {

	}

}
