package lk.agritech.connect.prices.internal.domain;

import java.math.BigDecimal;

/**
 * A row of a price file that passed every check and can be saved.
 *
 * @param line line number in the file, to report it if saving fails
 * @param varietyId {@code null} when the row gives no variety
 * @param minLkr lowest price in rupees, or {@code null}
 * @param maxLkr highest price in rupees, or {@code null}
 * @param avgLkr average price in rupees, or {@code null}
 */
public record NewPrice(int line, int cropId, Integer varietyId, int marketId, PriceType priceType, short unitId,
		BigDecimal minLkr, BigDecimal maxLkr, BigDecimal avgLkr) {

	public PriceKey key() {
		return new PriceKey(this.cropId, this.varietyId, this.marketId, this.priceType);
	}

}
