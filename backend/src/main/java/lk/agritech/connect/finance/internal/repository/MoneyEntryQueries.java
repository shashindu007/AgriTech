package lk.agritech.connect.finance.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Adds up the {@code farm_money_entries} view (ATC-030), with plain SQL. Income has a
 * farmer; a cost only has a crop cycle, so the caller passes in the farmer's own cycles.
 */
@Repository
public class MoneyEntryQueries {

	/**
	 * One row for each kind of cost and income of each crop, never one for each entry.
	 */
	private static final String TOTALS = """
			select kind, type, crop_cycle_id, sum(amount_lkr) as amount_lkr, count(*) as entries
			from farm_money_entries
			where entry_date between :from and :to
			  and ((kind = 'COST' and crop_cycle_id = any(:cycleIds))
			       or (kind = 'INCOME' and farmer_id = :farmerId))
			  and (cast(:cycleId as bigint) is null or crop_cycle_id = :cycleId)
			group by kind, type, crop_cycle_id
			""";

	private final JdbcClient jdbc;

	MoneyEntryQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The totals of these days, the first and last day included.
	 * @param cycleIds all crop cycles of this farmer
	 * @param cycleId only this one of them, or null for all and for income without a crop
	 */
	public List<EntryTotal> totals(long farmerId, Collection<Long> cycleIds, Long cycleId, LocalDate from,
			LocalDate to) {
		return this.jdbc.sql(TOTALS)
			.param("farmerId", farmerId)
			.param("cycleIds", cycleIds.toArray(Long[]::new))
			.param("cycleId", cycleId, Types.BIGINT)
			.param("from", from)
			.param("to", to)
			.query(MoneyEntryQueries::row)
			.list();
	}

	private static EntryTotal row(ResultSet row, int number) throws SQLException {
		return new EntryTotal(Kind.valueOf(row.getString("kind")), row.getString("type"),
				row.getObject("crop_cycle_id", Long.class), row.getBigDecimal("amount_lkr"), row.getInt("entries"));
	}

	/** Money that was spent, or money that came in. */
	public enum Kind {

		COST, INCOME

	}

	/**
	 * What was spent on, or received from, one type for one crop.
	 *
	 * @param type a {@code CostCategory} or an {@code IncomeSource}
	 * @param cropCycleId null for income without a crop
	 * @param entries how many records were added up
	 */
	public record EntryTotal(Kind kind, String type, Long cropCycleId, BigDecimal amountLkr, int entries) {

	}

}
