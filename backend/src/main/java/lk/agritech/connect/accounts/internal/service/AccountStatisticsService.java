package lk.agritech.connect.accounts.internal.service;

import lk.agritech.connect.accounts.AccountStatistics;
import lk.agritech.connect.accounts.AccountStatisticsApi;
import lk.agritech.connect.accounts.internal.repository.AccountStatisticsQueries;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Counts accounts for the platform statistics ({@link AccountStatisticsApi}). */
@Service
class AccountStatisticsService implements AccountStatisticsApi {

	private final AccountStatisticsQueries queries;

	AccountStatisticsService(AccountStatisticsQueries queries) {
		this.queries = queries;
	}

	@Override
	@Transactional(readOnly = true)
	public AccountStatistics countAccounts() {
		return new AccountStatistics(this.queries.countActive(), this.queries.countActiveByRole());
	}

}
