package lk.agritech.connect.accounts;

/** Counts of accounts for the platform statistics (ATC-096). Totals only, no people. */
public interface AccountStatisticsApi {

	/** The accounts that can be used now. */
	AccountStatistics countAccounts();

}
