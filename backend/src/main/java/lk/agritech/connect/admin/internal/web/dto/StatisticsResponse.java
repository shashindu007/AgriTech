package lk.agritech.connect.admin.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.accounts.AccountStatistics;
import lk.agritech.connect.marketplace.TradePeriod.DayCount;

/**
 * Totals of the whole platform (ATC-096), without personal data.
 *
 * @param readAt when the totals were counted
 */
public record StatisticsResponse(Instant readAt, Now now, Period period) {

	/**
	 * What is true at this moment.
	 */
	@Schema(name = "StatisticsNow")
	public record Now(@Schema(
			description = "Accounts that can be used. One with two roles counts in both.") AccountStatistics accounts,
			long growingCrops, @Schema(description = "Listings that buyers can see.") long listings,
			@Schema(description = "Agreed, but not completed or cancelled yet.") long openOrders,
			@Schema(description = "What was agreed for the open orders, in rupees. Not a completed sale.") BigDecimal openOrdersValue,
			@Schema(description = "Weather alerts for today or later on growing crops, one for each crop and day.") long weatherAlerts) {

	}

	/**
	 * What happened on these days in Sri Lanka, both included.
	 */
	@Schema(name = "StatisticsPeriod")
	public record Period(LocalDate from, LocalDate to, long newOrders, long completedOrders,
			@Schema(description = "The final value of the completed orders, in rupees.") BigDecimal completedValue,
			long cancelledOrders,
			@Schema(description = "New orders of every day, the oldest first.") List<DayCount> newOrdersPerDay) {

	}

}
