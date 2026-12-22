package lk.agritech.connect.prices.internal.repository;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.prices.internal.domain.PriceCorrection;
import lk.agritech.connect.prices.internal.domain.PriceLookup;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for correcting a saved reference price (ATC-051), with plain SQL. Values
 * from the admin are always parameters, never part of the SQL text (SQL injection).
 */
@Repository
public class PriceCorrectionQueries {

	/**
	 * Locks the row until the transaction ends, so two admins correcting the same price
	 * at once cannot both read the same "before" values.
	 */
	private static final String SELECT_FOR_UPDATE = """
			select u.code as unit_code, mp.price_min_lkr, mp.price_max_lkr, mp.price_avg_lkr
			from market_prices mp
			    join units u on u.id = mp.unit_id
			where mp.id = :id
			for update of mp
			""";

	/**
	 * A unit by its code (KG) or English name (Kilogram), any upper or lower case. A
	 * deactivated unit (ATC-098) is found only when the price already has it.
	 */
	private static final String SELECT_UNIT = """
			select id, code, kind from units
			where (lower(code) = lower(:unit) or lower(name_en) = lower(:unit))
			  and (is_active or code = :savedUnit)
			""";

	private static final String UPDATE_PRICE = """
			update market_prices
			set unit_id = :unitId, price_min_lkr = :min, price_max_lkr = :max, price_avg_lkr = :avg,
			    updated_at = now()
			where id = :id
			""";

	private final JdbcClient jdbc;

	PriceCorrectionQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The values of a saved price, locked for a correction; empty when it does not exist.
	 */
	public Optional<PriceCorrection.Values> lockValues(long priceId) {
		return this.jdbc.sql(SELECT_FOR_UPDATE)
			.param("id", priceId)
			.query((row, number) -> new PriceCorrection.Values(row.getString("unit_code"),
					row.getBigDecimal("price_min_lkr"), row.getBigDecimal("price_max_lkr"),
					row.getBigDecimal("price_avg_lkr")))
			.optional();
	}

	/**
	 * The unit with this code or name, or empty when there is none to choose.
	 * @param savedUnitCode the unit the price has now, which it may keep even when the
	 * unit was deactivated
	 */
	public Optional<PriceLookup.Unit> findUnit(String codeOrName, String savedUnitCode) {
		return this.jdbc.sql(SELECT_UNIT)
			.param("unit", codeOrName.strip())
			.param("savedUnit", savedUnitCode)
			.query((row, number) -> new PriceLookup.Unit(row.getShort("id"), row.getString("code"),
					row.getString("kind")))
			.optional();
	}

	/** Saves the corrected values and the time of the change. */
	public void update(long priceId, short unitId, BigDecimal min, BigDecimal max, BigDecimal avg) {
		// HashMap, because Map.of does not allow null values (a price can be empty)
		Map<String, Object> params = new HashMap<>();
		params.put("id", priceId);
		params.put("unitId", unitId);
		params.put("min", min);
		params.put("max", max);
		params.put("avg", avg);
		this.jdbc.sql(UPDATE_PRICE).params(params).update();
	}

}
