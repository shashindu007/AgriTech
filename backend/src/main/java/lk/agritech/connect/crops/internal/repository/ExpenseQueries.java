package lk.agritech.connect.crops.internal.repository;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.LocalDate;

import lk.agritech.connect.crops.internal.domain.ExpenseCategory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Saves the costs of a crop cycle (ATC-019, ATC-020), with plain SQL. */
@Repository
public class ExpenseQueries {

	private static final String INSERT = """
			insert into expenses (crop_cycle_id, activity_id, category, amount_lkr, expense_date)
			values (:cycleId, :activityId, :category, :amount, :date)
			returning id
			""";

	private final JdbcClient jdbc;

	ExpenseQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param activityId the work that was paid for, or null
	 * @return the ID of the new expense
	 */
	public long insert(long cycleId, Long activityId, ExpenseCategory category, BigDecimal amountLkr, LocalDate date) {
		return this.jdbc.sql(INSERT)
			.param("cycleId", cycleId)
			.param("activityId", activityId, Types.BIGINT)
			.param("category", category.name())
			.param("amount", amountLkr)
			.param("date", date)
			.query(Long.class)
			.single();
	}

}
