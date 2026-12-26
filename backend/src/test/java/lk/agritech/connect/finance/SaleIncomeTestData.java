package lk.agritech.connect.finance;

import java.time.Duration;

import org.springframework.jdbc.core.JdbcTemplate;

import static org.awaitility.Awaitility.await;

/**
 * For tests that complete an order: the income of the sale is saved a moment later, in
 * the background (ATC-072).
 */
public final class SaleIncomeTestData {

	private static final String WAITING = """
			select count(*) from event_publication
			where listener_id like '%SaleIncomeListener%' and completion_date is null
			""";

	private SaleIncomeTestData() {
	}

	/** Waits until the income of every completed order is saved. */
	public static void waitForSales(JdbcTemplate jdbc) {
		await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.queryForObject(WAITING, Integer.class) == 0);
	}

	/**
	 * Deletes all income. Call it before the orders are deleted: otherwise income that is
	 * still on its way would point to an order that is gone.
	 */
	public static void deleteAll(JdbcTemplate jdbc) {
		waitForSales(jdbc);
		jdbc.update("delete from farm_income");
	}

}
