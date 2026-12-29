package lk.agritech.connect.marketplace.internal.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import lk.agritech.connect.marketplace.OpenTrade;
import lk.agritech.connect.marketplace.TradePeriod.DayCount;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Totals of listings and orders (ATC-096), with plain SQL. Days are days in Sri Lanka.
 */
@Repository
public class StatisticsQueries {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private static final String OPEN = """
			select (select count(*) from produce_listings where status = 'ACTIVE') as listings,
			       count(*) as orders, coalesce(sum(total_amount_lkr), 0) as agreed_value
			from orders
			where status not in ('COMPLETED', 'CANCELLED')
			""";

	/** A day without an order has a row too, so a chart has no gaps. */
	private static final String CREATED_PER_DAY = """
			select cast(:from as date) + n as day, coalesce(o.orders, 0) as orders
			from generate_series(0, cast(:to as date) - cast(:from as date)) as n
			    left join (
			        select cast(created_at at time zone 'Asia/Colombo' as date) as day, count(*) as orders
			        from orders
			        where created_at >= :start and created_at < :end
			        group by 1
			    ) o on o.day = cast(:from as date) + n
			order by day
			""";

	private static final String COMPLETED = """
			select count(*) as orders, coalesce(sum(total_amount_lkr), 0) as value
			from orders
			where status = 'COMPLETED' and completed_at >= :start and completed_at < :end
			""";

	private static final String CANCELLED = """
			select count(*) from order_status_history
			where to_status = 'CANCELLED' and changed_at >= :start and changed_at < :end
			""";

	private final JdbcClient jdbc;

	StatisticsQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public OpenTrade countOpen() {
		return this.jdbc.sql(OPEN)
			.query((row, number) -> new OpenTrade(row.getLong("listings"), row.getLong("orders"),
					row.getBigDecimal("agreed_value")))
			.single();
	}

	/** Every day from the first to the last, the oldest first. */
	public List<DayCount> countCreatedPerDay(LocalDate from, LocalDate to) {
		return this.jdbc.sql(CREATED_PER_DAY)
			.param("from", from)
			.param("to", to)
			.param("start", startOf(from))
			.param("end", startOf(to.plusDays(1)))
			.query((row, number) -> new DayCount(row.getObject("day", LocalDate.class), row.getLong("orders")))
			.list();
	}

	public Completed countCompleted(LocalDate from, LocalDate to) {
		return this.jdbc.sql(COMPLETED)
			.param("start", startOf(from))
			.param("end", startOf(to.plusDays(1)))
			.query((row, number) -> new Completed(row.getLong("orders"), row.getBigDecimal("value")))
			.single();
	}

	public long countCancelled(LocalDate from, LocalDate to) {
		return this.jdbc.sql(CANCELLED)
			.param("start", startOf(from))
			.param("end", startOf(to.plusDays(1)))
			.query(Long.class)
			.single();
	}

	private static OffsetDateTime startOf(LocalDate day) {
		return day.atStartOfDay(SRI_LANKA).toOffsetDateTime();
	}

	/** The orders that were completed, with their final value together. */
	public record Completed(long orders, BigDecimal value) {

	}

}
