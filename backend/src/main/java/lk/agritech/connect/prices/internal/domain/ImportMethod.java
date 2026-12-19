package lk.agritech.connect.prices.internal.domain;

/**
 * How prices came in. Same values as the {@code price_imports.method} check in the
 * database.
 */
public enum ImportMethod {

	/**
	 * Read from the source's website by a job (only after its reuse terms are confirmed).
	 */
	AUTO,

	/** An admin uploaded a CSV file. */
	FILE_UPLOAD,

	/** An admin typed one price into the form. */
	MANUAL

}
