package lk.agritech.connect.prices.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads the reference price list (ATC-047) with plain SQL.
 * <p>
 * The list needs names from tables of other modules (crops, units, districts through
 * markets). The prices module must not use their Java code, so it joins the tables in SQL
 * and only reads them. Newest report first, then by crop, market and price type, so the
 * order is the same on every page.
 */
@Repository
public class MarketPriceQueries {

	private static final String SELECT_PAGE = """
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
			order by mp.report_date desc, c.name_en, m.name, mp.price_type, mp.id
			limit :limit offset :offset
			""";

	private final JdbcClient jdbc;

	MarketPriceQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** One page of the list. {@code offset} is the number of rows to skip. */
	public List<MarketPriceRow> findPage(int limit, long offset) {
		return this.jdbc.sql(SELECT_PAGE)
			.param("limit", limit)
			.param("offset", offset)
			.query((row, number) -> toRow(row))
			.list();
	}

	/** How many reference prices there are in total. */
	public long count() {
		return this.jdbc.sql("select count(*) from market_prices").query(Long.class).single();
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

}
