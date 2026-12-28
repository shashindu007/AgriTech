package lk.agritech.connect.shared.security;

/**
 * Says whether an account is suspended or deleted (ATC-092). The accounts module answers;
 * the interface is here because every module may depend on shared, but shared on none.
 */
public interface BlockedAccounts {

	/**
	 * @return {@code false} also for an ID without an account
	 */
	boolean isBlocked(long userId);

}
