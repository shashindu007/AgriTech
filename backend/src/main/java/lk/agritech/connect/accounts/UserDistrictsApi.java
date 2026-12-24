package lk.agritech.connect.accounts;

import java.util.Set;

/** What other modules may ask about where a user is (ATC-095). */
public interface UserDistrictsApi {

	/**
	 * The districts in the profiles of a user. Empty when no profile has one. Only
	 * farmers have a profile with a district until ATC-007 and ATC-008 are merged; then
	 * add the profiles of buyers, dealers and officers.
	 */
	Set<Short> districtsOf(long userId);

}
