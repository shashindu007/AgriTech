package lk.agritech.connect.prices.internal.domain;

import java.time.LocalDate;

/**
 * What the user wants to see in the reference price list (ATC-048). Every part is
 * optional: {@code null} means "do not filter on this".
 *
 * @param cropId only this crop
 * @param marketId only this market
 * @param priceType only this price type, so wholesale and retail are not mixed
 * @param from only reports on or after this date
 * @param to only reports on or before this date
 */
public record PriceFilter(Integer cropId, Integer marketId, PriceType priceType, LocalDate from, LocalDate to) {

	/** No filter: every price. */
	public static final PriceFilter NONE = new PriceFilter(null, null, null, null, null);

	/** True when the date range ends before it starts, so no price could ever match. */
	public boolean datesBackwards() {
		return this.from != null && this.to != null && this.from.isAfter(this.to);
	}

}
