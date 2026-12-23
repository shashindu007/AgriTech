package lk.agritech.connect.crops.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.crops.internal.domain.ExpenseCategory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for the costs of a crop cycle (ATC-019, ATC-020), with plain SQL. These
 * queries do not check the owner, so the service checks the crop cycle first.
 */
@Repository
public class ExpenseQueries {

	private static final String SELECT_EXPENSES = """
			select e.id, e.crop_cycle_id, e.category, e.amount_lkr, e.expense_date, e.description, used.product_name
			from expenses e
			    left join input_usages used on used.expense_id = e.id
			""";

	private static final String LIST = SELECT_EXPENSES + """
			where e.crop_cycle_id = :cycleId
			order by e.expense_date desc, e.id desc
			""";

	private static final String LIST_BETWEEN = SELECT_EXPENSES + """
			where e.crop_cycle_id in (:cycleIds) and e.expense_date between :from and :to
			order by e.expense_date, e.id
			""";

	private static final String FIND = SELECT_EXPENSES + "where e.id = :id";

	/**
	 * Only for an active cycle. The lock makes a stage change to "completed" wait, so no
	 * cost is added to a cycle that is finished at the same moment.
	 */
	private static final String INSERT = """
			insert into expenses (crop_cycle_id, activity_id, category, amount_lkr, expense_date, description)
			select c.id, :activityId, :category, :amount, :date, :description
			from crop_cycles c
			where c.id = :cycleId and c.status = 'ACTIVE'
			for share
			returning id
			""";

	private final JdbcClient jdbc;

	ExpenseQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The costs of a cycle, the latest first. */
	public List<ExpenseRow> list(long cycleId) {
		return this.jdbc.sql(LIST).param("cycleId", cycleId).query(ExpenseQueries::row).list();
	}

	/**
	 * The costs of these cycles from the first to the last day, in date order (ATC-024).
	 * @param cycleIds at least one
	 */
	public List<OfCycle<ExpenseRow>> listBetween(Collection<Long> cycleIds, LocalDate from, LocalDate to) {
		return this.jdbc.sql(LIST_BETWEEN)
			.param("cycleIds", cycleIds)
			.param("from", from)
			.param("to", to)
			.query((row, number) -> new OfCycle<>(row.getLong("crop_cycle_id"), row(row, number)))
			.list();
	}

	public ExpenseRow get(long expenseId) {
		return this.jdbc.sql(FIND).param("id", expenseId).query(ExpenseQueries::row).single();
	}

	/**
	 * @param activityId the work that was paid for, or null
	 * @return the ID of the new expense, or empty when the cycle is not active any more
	 */
	public Optional<Long> insert(long cycleId, Long activityId, Expense expense) {
		return this.jdbc.sql(INSERT)
			.param("cycleId", cycleId)
			.param("activityId", activityId, Types.BIGINT)
			.param("category", expense.category().name())
			.param("amount", expense.amountLkr())
			.param("date", expense.date())
			.param("description", expense.description(), Types.VARCHAR)
			.query(Long.class)
			.optional();
	}

	private static ExpenseRow row(ResultSet row, int number) throws SQLException {
		Expense expense = new Expense(ExpenseCategory.valueOf(row.getString("category")),
				row.getBigDecimal("amount_lkr"), row.getObject("expense_date", LocalDate.class),
				row.getString("description"));
		return new ExpenseRow(row.getLong("id"), expense, row.getString("product_name"));
	}

	/** Money spent on a crop cycle. The description is null when there is none. */
	public record Expense(ExpenseCategory category, BigDecimal amountLkr, LocalDate date, String description) {

	}

	/**
	 * A saved expense, with the product when it came from a fertilizer record (else
	 * null).
	 */
	public record ExpenseRow(long id, Expense expense, String productName) {

	}

}
