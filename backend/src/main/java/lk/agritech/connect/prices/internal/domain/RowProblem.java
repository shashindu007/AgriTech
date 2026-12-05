package lk.agritech.connect.prices.internal.domain;

/**
 * Why one row of a price file was rejected (ATC-051). The website uses the code to show
 * the message in the admin's language, so a code never changes once it is used.
 */
public enum RowProblem {

	/** A quote (") was opened but not closed on the same line. */
	BROKEN_QUOTES,

	/** The row does not have the 8 columns of the header. */
	WRONG_COLUMN_COUNT,

	/** A column that must have a value is empty. */
	MISSING_VALUE,

	/** No crop has this English name. */
	UNKNOWN_CROP,

	/** The crop has no variety with this name. */
	UNKNOWN_VARIETY,

	/** No market has this name. */
	UNKNOWN_MARKET,

	/** Not WHOLESALE, RETAIL or PRODUCER. */
	UNKNOWN_PRICE_TYPE,

	/** No unit has this code or name. */
	UNKNOWN_UNIT,

	/**
	 * The unit is an area unit (acre, perch ...): prices are per weight, volume or piece.
	 */
	UNIT_NOT_FOR_PRICES,

	/** The price is not a plain number with up to 2 decimals. */
	PRICE_NOT_A_NUMBER,

	/** The price is 0 or below 0. A price must be above 0. */
	PRICE_NOT_ABOVE_ZERO,

	/** The price does not fit the database (more than 10 digits before the point). */
	PRICE_TOO_LARGE,

	/** The lowest, highest and average price are all empty. */
	NO_PRICE,

	/** The lowest price is above the highest price. */
	MIN_ABOVE_MAX,

	/** The average is outside the lowest-to-highest range. */
	AVERAGE_OUTSIDE_RANGE,

	/**
	 * An earlier line of the same file has the same crop, variety, market and price type.
	 */
	DUPLICATE_IN_FILE,

	/** This price is already saved for the same source and report date. */
	ALREADY_SAVED

}
