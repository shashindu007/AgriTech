package lk.agritech.connect.accounts.internal.service;

import java.util.Set;

import lk.agritech.connect.accounts.UserDistrictsApi;
import lk.agritech.connect.accounts.internal.repository.UserDistrictQueries;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Answers {@link UserDistrictsApi}. */
@Service
class UserDistrictsService implements UserDistrictsApi {

	private final UserDistrictQueries queries;

	UserDistrictsService(UserDistrictQueries queries) {
		this.queries = queries;
	}

	@Override
	@Transactional(readOnly = true)
	public Set<Short> districtsOf(long userId) {
		return this.queries.find(userId);
	}

}
