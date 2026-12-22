package lk.agritech.connect.crops.internal.repository;

import java.math.BigDecimal;
import java.sql.Types;

import lk.agritech.connect.crops.internal.domain.InputType;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Saves what was put on a crop (ATC-019), with plain SQL. {@link FarmActivityQueries}
 * reads it together with its activity.
 */
@Repository
public class InputUsageQueries {

	private static final String INSERT = """
			insert into input_usages (activity_id, input_type, product_name, quantity, unit_id, expense_id)
			values (:activityId, :type, :productName, :quantity, :unitId, :expenseId)
			""";

	private final JdbcClient jdbc;

	InputUsageQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param expenseId its cost, or null when the farmer entered none
	 */
	public void insert(long activityId, InputType type, String productName, BigDecimal quantity, short unitId,
			Long expenseId) {
		this.jdbc.sql(INSERT)
			.param("activityId", activityId)
			.param("type", type.name())
			.param("productName", productName)
			.param("quantity", quantity)
			.param("unitId", unitId)
			.param("expenseId", expenseId, Types.BIGINT)
			.update();
	}

}
