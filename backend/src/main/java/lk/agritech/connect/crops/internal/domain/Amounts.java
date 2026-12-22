package lk.agritech.connect.crops.internal.domain;

import java.math.BigDecimal;

/**
 * Checks for amounts in crop records (ATC-016, ATC-018 to ATC-020). They match the
 * database types: quantities are {@code numeric(12,3)} and money is {@code numeric(12,2)}
 * in rupees.
 */
public final class Amounts {

	/** The largest {@code numeric(12,3)}: 9 digits before the point. */
	static final BigDecimal MAX_QUANTITY = new BigDecimal("999999999.999");

	/** The largest {@code numeric(12,2)}: 10 digits before the point. */
	static final BigDecimal MAX_MONEY = new BigDecimal("9999999999.99");

	private Amounts() {
	}

	/**
	 * ATC-019: a quantity is above 0, fits {@code numeric(12,3)} and has at most 3
	 * decimals. {@code null} passes; {@code @NotNull} reports a missing one.
	 * @param quantity the amount, for example of fertilizer or water
	 * @return whether it can be saved
	 */
	public static boolean isValidQuantity(BigDecimal quantity) {
		return quantity == null || fits(quantity, MAX_QUANTITY, 3);
	}

	/**
	 * ATC-019, ATC-020: a cost in rupees is above 0, fits {@code numeric(12,2)} and has
	 * at most 2 decimals (cents). {@code null} passes; {@code @NotNull} reports a missing
	 * one.
	 * @param amountLkr the cost in rupees
	 * @return whether it can be saved
	 */
	public static boolean isValidMoney(BigDecimal amountLkr) {
		return amountLkr == null || fits(amountLkr, MAX_MONEY, 2);
	}

	private static boolean fits(BigDecimal value, BigDecimal max, int decimals) {
		return value.signum() > 0 && value.compareTo(max) <= 0 && value.stripTrailingZeros().scale() <= decimals;
	}

}
