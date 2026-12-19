package lk.agritech.connect.prices.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.prices.internal.domain.PriceFilter;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads the reference price list (ATC-047), its filters (ATC-048) and when it was last
 * updated (ATC-050) with plain SQL.
 * <p>
 * The list needs names from tables of other modules (crops, units, districts through
 * markets). The prices module must not use their Java code, so it joins the tables in SQL
 * and only reads them. Newest report first, then by crop, market and price type, so the
 * order is the same on every page.
 * <p>
 * The SQL text is fixed: filters are named parameters, and an empty filter (null) matches
 * every row. A value from the user is never written into the SQL text, so it cannot
 * change the query (SQL injection).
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

	/**
	 * The filters (ATC-048). Each line is skipped when its value is null. The casts tell
	 * PostgreSQL the type of a null value. Both date ends count: "from 1 Nov to 25 Nov"
	 * includes reports of 1 Nov and 25 Nov. Only {@code market_prices} columns are used,
	 * so the count needs no joins.
	 */
	private static final String FILTER = """
			where (cast(:cropId as integer) is null or mp.crop_id = :cropId)
			  and (cast(:marketId as integer) is null or mp.market_id = :marketId)
			  and (cast(:priceType as varchar) is null or mp.price_type = :priceType)
			  and (cast(:from as date) is null or mp.report_date >= :from)
			  and (cast(:to as date) is null or mp.report_date <= :to)
			""";

	private static final String ORDER_AND_PAGE = """
			order by mp.report_date desc, c.name_en, m.name, mp.price_type, mp.id
			limit :limit offset :offset
			""";

	private static final String SELECT_PAGE = SELECT_COLUMNS + FILTER + ORDER_AND_PAGE;

	private static final String SELECT_BY_ID = SELECT_COLUMNS + "where mp.id = :id";

	/**
	 * How many prices match and when the newest of them was saved (ATC-050). Uses the
	 * same {@link #FILTER} as the page, so the page count always fits the rows.
	 */
	private static final String SUMMARY = """
			select count(*) as total_items, max(mp.updated_at) as last_updated_at
			from market_prices mp
			""" + FILTER;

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
		return this.jdbc.sql(SELECT_PAGE)
			.params(filterParams(filter))
			.param("limit", limit)
			.param("offset", offset)
			.query((row, number) -> toRow(row))
			.list();
	}

	/**
	 * How many prices match the filter and when the newest of them was last saved. Uses
	 * the same conditions as {@link #findPage}, so the page count always fits the rows.
	 */
	public PriceListSummary summary(PriceFilter filter) {
		return this.jdbc.sql(SUMMARY).params(filterParams(filter)).query((row, number) -> {
			OffsetDateTime lastUpdatedAt = row.getObject("last_updated_at", OffsetDateTime.class);
			return new PriceListSummary(row.getLong("total_items"),
					(lastUpdatedAt != null) ? lastUpdatedAt.toInstant() : null);
		}).single();
	}

	/** One price, for example the one an admin just added. */
	public Optional<MarketPriceRow> findById(long id) {
		return this.jdbc.sql(SELECT_BY_ID).param("id", id).query((row, number) -> toRow(row)).optional();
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

	/** The values for {@link #FILTER}. A filter the user did not choose is null. */
	private static Map<String, Object> filterParams(PriceFilter filter) {
		// HashMap, because Map.of does not allow null values
		Map<String, Object> params = new HashMap<>();
		params.put("cropId", filter.cropId());
		params.put("marketId", filter.marketId());
		params.put("priceType", (filter.priceType() != null) ? filter.priceType().name() : null);
		params.put("from", filter.from());
		params.put("to", filter.to());
		return params;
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

	/**
	 * How many prices match a filter, and when the newest of them was last saved.
	 * {@code lastUpdatedAt} is {@code null} when nothing matches.
	 */
	public record PriceListSummary(long totalItems, Instant lastUpdatedAt) {

	}

	/** A crop for the crop filter. */
	public record CropOption(int id, String nameEn, String nameSi, String nameTa) {

	}

	/** A market for the market filter. */
	public record MarketOption(int id, String name, short districtId) {

	}

}
