package lk.agritech.connect.prices.internal.domain;

import java.math.BigDecimal;

/**
 * Which way a farmer waits for a price (ATC-052). Each direction knows its own rules, so
 * nothing else has to ask which one it is. Same values as the
 * {@code price_alerts.direction} check in the database.
 */
public enum AlertDirection {

	/** The target or more, for example to sell. */
	AT_OR_ABOVE {

		@Override
		boolean reaches(BigDecimal price, BigDecimal target) {
			return price.compareTo(target) >= 0;
		}

		@Override
		BigDecimal withoutAverage(ReportedPrices reported) {
			return reported.min();
		}

	},

	/** The target or less, for example to buy. */
	AT_OR_BELOW {

		@Override
		boolean reaches(BigDecimal price, BigDecimal target) {
			return price.compareTo(target) <= 0;
		}

		@Override
		BigDecimal withoutAverage(ReportedPrices reported) {
			return reported.max();
		}

	};

	/** Whether the price is as good as the target, or better. */
	abstract boolean reaches(BigDecimal price, BigDecimal target);

	/**
	 * The price to compare when a report gives no average: the worst one for the farmer.
	 * When that one reaches the target, every price of the report does, so we never
	 * promise too much. {@code null} when the report does not give it.
	 */
	abstract BigDecimal withoutAverage(ReportedPrices reported);

	/** Whether the farmer likes this price more than the other one. Equal is not more. */
	public boolean isBetter(BigDecimal price, BigDecimal other) {
		return price.compareTo(other) != 0 && reaches(price, other);
	}

}
