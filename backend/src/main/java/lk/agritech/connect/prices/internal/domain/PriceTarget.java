package lk.agritech.connect.prices.internal.domain;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * The price a farmer waits for (ATC-052), for example "Rs 350 or more".
 *
 * @param price in rupees for one unit, above 0
 */
public record PriceTarget(AlertDirection direction, BigDecimal price) {

	/**
	 * The reported price that reaches this target, or empty when it is not reached. The
	 * average is compared. Without an average it is the price the direction chooses, and
	 * without that one we do not know enough to tell the farmer anything.
	 */
	public Optional<BigDecimal> reachedBy(ReportedPrices reported) {
		BigDecimal compared = (reported.avg() != null) ? reported.avg() : this.direction.withoutAverage(reported);
		return Optional.ofNullable(compared).filter((price) -> this.direction.reaches(price, this.price));
	}

}
