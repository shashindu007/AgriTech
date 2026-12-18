package lk.agritech.connect.prices.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads the price history of one crop, market and price type for the trend chart
 * (ATC-049), with plain SQL like {@link MarketPriceQueries}.
 * <p>
 * The SQL text is fixed and every value is a named parameter, so a value from the user
 * can never change the query (SQL injection). Other modules' tables (units, crop
 * varieties) are only read, never written.
 */
@Repository
public class PriceTrendQueries {

	/** The same three choices in both queries, so they always read the same prices. */
	private static final String SAME_CHOICE = """
			where mp.crop_id = :cropId
			  and mp.market_id = :marketId
			  and mp.price_type = :priceType
			""";

	/** The newest report on or before "to" (any date when "to" is null). */
	private static final String SELECT_NEWEST_DATE = "select max(mp.report_date) from market_prices mp\n" + SAME_CHOICE
			+ "  and (cast(:to as date) is null or mp.report_date <= :to)\n";

	/**
	 * Ordered by line (variety, unit, source) and then by date, so the service can build
	 * each line in one pass. A line has at most one price per date (unique key
	 * {@code market_prices_report_uk}).
	 */
	private static final String SELECT_POINTS = """
			select mp.report_date, cv.name as variety_name, u.code as unit_code, u.name_en as unit_name_en,
			       u.name_si as unit_name_si, u.name_ta as unit_name_ta, s.code as source_code, s.name as source_name,
			       s.update_frequency as source_update_frequency, mp.price_min_lkr, mp.price_max_lkr, mp.price_avg_lkr
			from market_prices mp
			    left join crop_varieties cv on cv.id = mp.variety_id
			    join units u on u.id = mp.unit_id
			    join price_sources s on s.id = mp.source_id
			""" + SAME_CHOICE + """
			  and mp.report_date between :from and :to
			order by cv.name nulls first, u.code, s.code, mp.report_date
			""";

	private final JdbcClient jdbc;

	PriceTrendQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The newest report date for this crop, market and price type, on or before
	 * {@code to}. {@code null} when there is none.
	 */
	public LocalDate findNewestReportDate(int cropId, int marketId, PriceType priceType, LocalDate to) {
		Map<String, Object> params = choiceParams(cropId, marketId, priceType);
		params.put("to", to);
		return this.jdbc.sql(SELECT_NEWEST_DATE).params(params).query(LocalDate.class).optional().orElse(null);
	}

	/**
	 * Every price of this crop, market and price type from {@code from} to {@code to}.
	 */
	public List<PriceTrendRow> findPoints(int cropId, int marketId, PriceType priceType, LocalDate from, LocalDate to) {
		Map<String, Object> params = choiceParams(cropId, marketId, priceType);
		params.put("from", from);
		params.put("to", to);
		return this.jdbc.sql(SELECT_POINTS).params(params).query((row, number) -> toRow(row)).list();
	}

	private static Map<String, Object> choiceParams(int cropId, int marketId, PriceType priceType) {
		// HashMap, because Map.of does not allow null values ("to" may be null)
		Map<String, Object> params = new HashMap<>();
		params.put("cropId", cropId);
		params.put("marketId", marketId);
		params.put("priceType", priceType.name());
		return params;
	}

	private static PriceTrendRow toRow(ResultSet row) throws SQLException {
		String frequency = row.getString("source_update_frequency");
		return new PriceTrendRow(row.getObject("report_date", LocalDate.class), row.getString("variety_name"),
				row.getString("unit_code"), row.getString("unit_name_en"), row.getString("unit_name_si"),
				row.getString("unit_name_ta"), row.getString("source_code"), row.getString("source_name"),
				(frequency != null) ? UpdateFrequency.valueOf(frequency) : null, row.getBigDecimal("price_min_lkr"),
				row.getBigDecimal("price_max_lkr"), row.getBigDecimal("price_avg_lkr"));
	}

}
