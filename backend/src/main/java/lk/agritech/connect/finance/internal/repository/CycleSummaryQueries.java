package lk.agritech.connect.finance.internal.repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.finance.internal.domain.CostCategory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads the {@code crop_cycle_summary} view (ATC-026 to ATC-028), with plain SQL. It does
 * not know who owns a cycle: the caller asks {@code FarmsApi} for the farmer's plots
 * first and passes them in.
 */
@Repository
public class CycleSummaryQueries {

	private static final String SELECT = """
			select crop_cycle_id, plot_id, crop_id, status, planting_date, expense_count, expense_total_lkr,
			       seed_lkr, fertilizer_lkr, pesticide_lkr, labour_lkr, machinery_lkr, transport_lkr, water_lkr,
			       other_lkr, first_expense_date, last_expense_date, income_count, income_total_lkr, result_lkr
			from crop_cycle_summary
			where plot_id in (:plotIds)
			""";

	private static final String FIND = SELECT + " and crop_cycle_id = :cycleId";

	/** Growing crops first, then the newest planting. */
	private static final String LIST = SELECT
			+ " order by (status = 'ACTIVE') desc, planting_date desc, crop_cycle_id desc";

	private final JdbcClient jdbc;

	CycleSummaryQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Empty when the cycle does not exist or is not on one of these plots. */
	public Optional<SummaryRow> find(long cycleId, Collection<Long> plotIds) {
		if (plotIds.isEmpty()) {
			return Optional.empty();
		}
		return this.jdbc.sql(FIND)
			.param("plotIds", plotIds)
			.param("cycleId", cycleId)
			.query(CycleSummaryQueries::row)
			.optional();
	}

	public List<SummaryRow> list(Collection<Long> plotIds) {
		if (plotIds.isEmpty()) {
			return List.of();
		}
		return this.jdbc.sql(LIST).param("plotIds", plotIds).query(CycleSummaryQueries::row).list();
	}

	private static SummaryRow row(ResultSet rs, int rowNum) throws SQLException {
		Map<CostCategory, BigDecimal> byCategory = new EnumMap<>(CostCategory.class);
		for (CostCategory category : CostCategory.values()) {
			byCategory.put(category, rs.getBigDecimal(category.column()));
		}
		return new SummaryRow(rs.getLong("crop_cycle_id"), rs.getLong("plot_id"), rs.getInt("crop_id"),
				rs.getString("status"), date(rs, "planting_date"), rs.getInt("expense_count"),
				rs.getBigDecimal("expense_total_lkr"), byCategory, date(rs, "first_expense_date"),
				date(rs, "last_expense_date"), rs.getInt("income_count"), rs.getBigDecimal("income_total_lkr"),
				rs.getBigDecimal("result_lkr"));
	}

	private static LocalDate date(ResultSet rs, String column) throws SQLException {
		Date date = rs.getDate(column);
		return (date != null) ? date.toLocalDate() : null;
	}

	/**
	 * One row of the view.
	 *
	 * @param byCategory every category, 0 when nothing was spent on it
	 * @param firstExpenseDate null when there is no cost yet
	 * @param resultLkr income minus costs; null when the costs or the income are missing
	 */
	public record SummaryRow(long cropCycleId, long plotId, int cropId, String status, LocalDate plantingDate,
			int expenseCount, BigDecimal totalLkr, Map<CostCategory, BigDecimal> byCategory, LocalDate firstExpenseDate,
			LocalDate lastExpenseDate, int incomeCount, BigDecimal incomeTotalLkr, BigDecimal resultLkr) {

	}

}
