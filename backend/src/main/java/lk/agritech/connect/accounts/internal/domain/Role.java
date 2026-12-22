package lk.agritech.connect.accounts.internal.domain;

/**
 * The roles of the {@code roles} table, with their fixed IDs. The name is what the access
 * token carries, so {@code @PreAuthorize("hasRole('FARMER')")} matches it.
 */
public enum Role {

	FARMER(1), BUYER(2), DEALER(3), OFFICER(4), ADMIN(5);

	private final short id;

	Role(int id) {
		this.id = (short) id;
	}

	public short id() {
		return this.id;
	}

}
