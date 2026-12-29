package lk.agritech.connect.marketplace;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * What happened to orders in some days (ATC-096). An order can be created in one period
 * and completed in the next.
 *
 * @param completedValue the final value of the orders completed in these days, in rupees.
 * The two sides pay each other directly, so it is what they confirmed, not what was paid.
 * @param createdPerDay every day, also with 0, the oldest first
 */
public record TradePeriod(long completed, BigDecimal completedValue, long cancelled, List<DayCount> createdPerDay) {

	/** How many orders were created on one day. */
	public record DayCount(LocalDate day, long orders) {

	}

	public long created() {
		return this.createdPerDay.stream().mapToLong(DayCount::orders).sum();
	}

}
