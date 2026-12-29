package lk.agritech.connect.marketplace;

import java.time.LocalDate;

/**
 * Totals of the marketplace for the platform statistics (ATC-096). They never say who
 * sells or buys.
 */
public interface MarketplaceStatisticsApi {

	/** What is open at this moment. */
	OpenTrade countOpen();

	/**
	 * What happened on these days in Sri Lanka, both included.
	 */
	TradePeriod countBetween(LocalDate from, LocalDate to);

}
