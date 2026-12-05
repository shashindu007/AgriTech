package lk.agritech.connect.prices.internal.domain;

/**
 * How a price import ended. Same values as the {@code price_imports.status} check in the
 * database.
 */
public enum ImportStatus {

	/** Still running. Only seen inside the import's own transaction. */
	RUNNING,

	/** Every row was saved. */
	SUCCEEDED,

	/** Some rows were saved and some were rejected. */
	PARTIAL,

	/** No row could be saved. */
	FAILED;

	/**
	 * The status for an import that saved {@code imported} rows and rejected
	 * {@code rejected}.
	 */
	public static ImportStatus of(int imported, int rejected) {
		if (imported == 0) {
			return FAILED;
		}
		return (rejected == 0) ? SUCCEEDED : PARTIAL;
	}

}
