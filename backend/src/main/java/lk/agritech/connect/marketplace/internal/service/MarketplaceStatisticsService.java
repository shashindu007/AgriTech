package lk.agritech.connect.marketplace.internal.service;

import java.time.LocalDate;

import lk.agritech.connect.marketplace.MarketplaceStatisticsApi;
import lk.agritech.connect.marketplace.OpenTrade;
import lk.agritech.connect.marketplace.TradePeriod;
import lk.agritech.connect.marketplace.internal.repository.StatisticsQueries;
import lk.agritech.connect.marketplace.internal.repository.StatisticsQueries.Completed;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Totals for the platform statistics ({@link MarketplaceStatisticsApi}). */
@Service
@Transactional(readOnly = true)
class MarketplaceStatisticsService implements MarketplaceStatisticsApi {

	private final StatisticsQueries queries;

	MarketplaceStatisticsService(StatisticsQueries queries) {
		this.queries = queries;
	}

	@Override
	public OpenTrade countOpen() {
		return this.queries.countOpen();
	}

	@Override
	public TradePeriod countBetween(LocalDate from, LocalDate to) {
		Completed completed = this.queries.countCompleted(from, to);
		return new TradePeriod(completed.orders(), completed.value(), this.queries.countCancelled(from, to),
				this.queries.countCreatedPerDay(from, to));
	}

}
