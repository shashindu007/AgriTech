package lk.agritech.connect.prices.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.prices.internal.domain.PriceFilter;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads the reference price list (ATC-047) and its filters (ATC-048) with plain SQL.
 * <p>
 * The list needs names from tables of other modules (crops, units, districts through
 * markets). The prices module must not use their Java code, so it joins the tables in SQL
 * and only reads them. Newest report first, then by crop, market and price type, so the
 * order is the same on every page.
 * <p>
 * Filters are added as fixed SQL conditions with named parameters. A value from the user
 * is never written into the SQL text, so it cannot change the query (SQL injection).
 */
@Repository
public class MarketPriceQueries {

	private static final String SELECT_COLUMNS = """
			select mp.id, mp.crop_id, c.name_en as crop_name_en, c.name_si as crop_name_si,
			       c.name_ta as crop_name_ta, cv.name as variety_name, m.id as market_id, m.name as market_name,
			       m.district_id, mp.price_type, u.code as unit_code, u.name_en as unit_name_en,
			       u.name_si as unit_name_si, u.name_ta as unit_name_ta, mp.price_min_lkr, mp.price_max_lkr,
			       mp.price_avg_lkr, mp.report_date, s.code as source_code, s.name as source_name,
			       s.update_frequency as source_update_frequency, mp.updated_at
			from market_prices mp
			    join crops c on c.id = mp.crop_id
			    left join crop_varieties cv on cv.id = mp.variety_id
			    join markets m on m.id = mp.market_id
			    join units u on u.id = mp.unit_id
			    join price_sources s on s.id = mp.source_id
			""";

	private static final String ORDER_AND_PAGE = """
			order by mp.report_date desc, c.name_en, m.name, mp.price_type, mp.id
			limit :limit offset :offset
			""";

	/** Crops that have at least one price, so a filter never offers an empty choice. */
	private static final String SELECT_FILTER_CROPS = """
			select c.id, c.name_en, c.name_si, c.name_ta
			from crops c
			where exists (select 1 from market_prices mp where mp.crop_id = c.id)
			order by c.name_en, c.id
			""";

	/** Markets that have at least one price. */
	private static final String SELECT_FILTER_MARKETS = """
			select m.id, m.name, m.district_id
			from markets m
			where exists (select 1 from market_prices mp where mp.market_id = m.id)
			order by m.name, m.id
			""";

	private final JdbcClient jdbc;

	MarketPriceQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * One page of the prices that match the filter. {@code offset} is the number of rows
	 * to skip.
	 */
	public List<MarketPriceRow> findPage(PriceFilter filter, int limit, long offset) {
		Where where = where(filter);
		return this.jdbc.sql(SELECT_COLUMNS + where.sql() + ORDER_AND_PAGE)
			.params(where.params())
			.param("limit", limit)
			.param("offset", offset)
			.query((row, number) -> toRow(row))
			.list();
	}

	/**
	 * How many prices match the filter. Uses the same conditions as {@link #findPage}, so
	 * the page count always fits the rows.
	 */
	public long count(PriceFilter filter) {
		Where where = where(filter);
		return this.jdbc.sql("select count(*) from market_prices mp\n" + where.sql())
			.params(where.params())
			.query(Long.class)
			.single();
	}

	/** Crops to offer in the crop filter, by English name. */
	public List<CropOption> findFilterCrops() {
		return this.jdbc.sql(SELECT_FILTER_CROPS)
			.query((row, number) -> new CropOption(row.getInt("id"), row.getString("name_en"), row.getString("name_si"),
					row.getString("name_ta")))
			.list();
	}

	/** Markets to offer in the market filter, by name. */
	public List<MarketOption> findFilterMarkets() {
		return this.jdbc.sql(SELECT_FILTER_MARKETS)
			.query((row, number) -> new MarketOption(row.getInt("id"), row.getString("name"),
					row.getShort("district_id")))
			.list();
	}

	/**
	 * The {@code where} part for a filter. Only the parts the user chose are added. The
	 * conditions use only {@code market_prices} columns, so the count needs no joins.
	 */
	private static Where where(PriceFilter filter) {
		List<String> conditions = new ArrayList<>();
		Map<String, Object> params = new HashMap<>();
		if (filter.cropId() != null) {
			conditions.add("mp.crop_id = :cropId");
			params.put("cropId", filter.cropId());
		}
		if (filter.marketId() != null) {
			conditions.add("mp.market_id = :marketId");
			params.put("marketId", filter.marketId());
		}
		if (filter.priceType() != null) {
			conditions.add("mp.price_type = :priceType");
			params.put("priceType", filter.priceType().name());
		}
		// Both ends count: "from 1 Nov to 25 Nov" includes reports of 1 Nov and 25 Nov
		if (filter.from() != null) {
			conditions.add("mp.report_date >= :from");
			params.put("from", filter.from());
		}
		if (filter.to() != null) {
			conditions.add("mp.report_date <= :to");
			params.put("to", filter.to());
		}
		String sql = conditions.isEmpty() ? "" : "where " + String.join("\n  and ", conditions) + "\n";
		return new Where(sql, params);
	}

	private static MarketPriceRow toRow(ResultSet row) throws SQLException {
		String frequency = row.getString("source_update_frequency");
		return new MarketPriceRow(row.getLong("id"), row.getInt("crop_id"), row.getString("crop_name_en"),
				row.getString("crop_name_si"), row.getString("crop_name_ta"), row.getString("variety_name"),
				row.getInt("market_id"), row.getString("market_name"), row.getShort("district_id"),
				PriceType.valueOf(row.getString("price_type")), row.getString("unit_code"),
				row.getString("unit_name_en"), row.getString("unit_name_si"), row.getString("unit_name_ta"),
				row.getBigDecimal("price_min_lkr"), row.getBigDecimal("price_max_lkr"),
				row.getBigDecimal("price_avg_lkr"), row.getObject("report_date", LocalDate.class),
				row.getString("source_code"), row.getString("source_name"),
				(frequency != null) ? UpdateFrequency.valueOf(frequency) : null,
				row.getObject("updated_at", OffsetDateTime.class).toInstant());
	}

	/** A crop for the crop filter. */
	public record CropOption(int id, String nameEn, String nameSi, String nameTa) {

	}

	/** A market for the market filter. */
	public record MarketOption(int id, String name, short districtId) {

	}

	/** SQL conditions and their values. */
	private record Where(String sql, Map<String, Object> params) {

	}

}
