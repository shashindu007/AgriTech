package lk.agritech.connect.prices.internal.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One correction of a saved reference price (ATC-051): who changed what, when and why,
 * with the values before and after. This is what the audit history keeps (ATC-097).
 *
 * @param priceId the corrected {@code market_prices} row
 * @param correctedBy the ID of the admin
 * @param correctedAt when the correction was saved
 * @param reason why, in the admin's words
 * @param before the values that were saved
 * @param after the values saved now
 */
public record PriceCorrection(long priceId, long correctedBy, Instant correctedAt, String reason, Values before,
		Values after) {

	/**
	 * The values a correction may change. A price that is not given is {@code null}.
	 *
	 * @param unitCode for example {@code KG}
	 */
	public record Values(String unitCode, BigDecimal minLkr, BigDecimal maxLkr, BigDecimal avgLkr) {

		/**
		 * Same unit and same prices: {@code 380} and {@code 380.00} count as the same.
		 */
		public boolean sameAs(Values other) {
			return this.unitCode.equals(other.unitCode) && same(this.minLkr, other.minLkr)
					&& same(this.maxLkr, other.maxLkr) && same(this.avgLkr, other.avgLkr);
		}

		private static boolean same(BigDecimal a, BigDecimal b) {
			return (a == null) ? b == null : (b != null && a.compareTo(b) == 0);
		}

	}

}
