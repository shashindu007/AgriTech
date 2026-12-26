package lk.agritech.connect.finance.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.finance.internal.domain.IncomeSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for {@code farm_income} (ATC-027), with plain SQL. It does not check who
 * owns the crop cycle, so the service does that first.
 */
@Repository
public class IncomeQueries {

	private static final String LIST = """
			select id, crop_cycle_id, source, amount_lkr, income_date, description
			from farm_income
			where farmer_id = :farmerId
			order by income_date desc, id desc
			""";

	private static final String INSERT = """
			insert into farm_income (farmer_id, crop_cycle_id, source, amount_lkr, income_date, description)
			values (:farmerId, :cycleId, :source, :amount, :date, :description)
			returning id
			""";

	private final JdbcClient jdbc;

	IncomeQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** All income of a farmer, the latest first. */
	public List<IncomeRow> list(long farmerId) {
		return this.jdbc.sql(LIST).param("farmerId", farmerId).query(IncomeQueries::row).list();
	}

	/** Returns the ID of the new row. */
	public long insert(long farmerId, Income income) {
		return this.jdbc.sql(INSERT)
			.param("farmerId", farmerId)
			.param("cycleId", income.cropCycleId(), Types.BIGINT)
			.param("source", income.source().name())
			.param("amount", income.amountLkr())
			.param("date", income.date())
			.param("description", income.description(), Types.VARCHAR)
			.query(Long.class)
			.single();
	}

	private static IncomeRow row(ResultSet row, int number) throws SQLException {
		Income income = new Income(IncomeSource.valueOf(row.getString("source")), row.getBigDecimal("amount_lkr"),
				row.getObject("income_date", LocalDate.class), row.getObject("crop_cycle_id", Long.class),
				row.getString("description"));
		return new IncomeRow(row.getLong("id"), income);
	}

	/**
	 * Money received.
	 *
	 * @param cropCycleId null when no crop was chosen
	 * @param description null when there is none
	 */
	public record Income(IncomeSource source, BigDecimal amountLkr, LocalDate date, Long cropCycleId,
			String description) {

	}

	/** Saved income. */
	public record IncomeRow(long id, Income income) {

	}

}
