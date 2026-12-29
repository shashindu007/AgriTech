package lk.agritech.connect.prices;

import java.math.BigDecimal;

import lk.agritech.connect.prices.internal.domain.AlertDirection;
import lk.agritech.connect.prices.internal.domain.PriceTarget;
import lk.agritech.connect.prices.internal.domain.ReportedPrices;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * When a reference price reaches the target of an alert (ATC-052), without a database.
 * Made-up prices only (docs/rules/README.md).
 */
class PriceTargetTests {

	@ParameterizedTest
	@CsvSource({ "AT_OR_ABOVE, 349.99, false", "AT_OR_ABOVE, 350, true", "AT_OR_ABOVE, 380, true",
			"AT_OR_BELOW, 350.01, false", "AT_OR_BELOW, 350, true", "AT_OR_BELOW, 300, true" })
	void theAverageIsCompared(AlertDirection direction, BigDecimal average, boolean reached) {
		PriceTarget target = new PriceTarget(direction, new BigDecimal("350.00"));

		// The lowest and the highest price alone would never reach it
		assertThat(
				target.reachedBy(new ReportedPrices(new BigDecimal("100"), new BigDecimal("900"), average)).isPresent())
			.isEqualTo(reached);
	}

	/** Then every price of the report reaches the target. */
	@ParameterizedTest
	@CsvSource({ "AT_OR_ABOVE, 340, 400,", "AT_OR_ABOVE, 350, 400, 350", "AT_OR_BELOW, 300, 360,",
			"AT_OR_BELOW, 300, 350, 350" })
	void withoutAnAverageTheWorstPriceForTheFarmerIsCompared(AlertDirection direction, BigDecimal min, BigDecimal max,
			BigDecimal reachedBy) {
		PriceTarget target = new PriceTarget(direction, new BigDecimal("350.00"));

		assertThat(target.reachedBy(new ReportedPrices(min, max, null)).orElse(null)).isEqualTo(reachedBy);
	}

	@Test
	void withoutThatPriceNothingIsKnown() {
		BigDecimal price = new BigDecimal("350.00");

		assertThat(new PriceTarget(AlertDirection.AT_OR_ABOVE, price)
			.reachedBy(new ReportedPrices(null, new BigDecimal("900"), null))).isEmpty();
		assertThat(new PriceTarget(AlertDirection.AT_OR_BELOW, price)
			.reachedBy(new ReportedPrices(new BigDecimal("100"), null, null))).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({ "AT_OR_ABOVE, 400, 380, true", "AT_OR_ABOVE, 380, 400, false", "AT_OR_ABOVE, 380.00, 380, false",
			"AT_OR_BELOW, 300, 320, true", "AT_OR_BELOW, 320, 300, false", "AT_OR_BELOW, 300, 300.00, false" })
	void theBetterPriceDependsOnTheDirection(AlertDirection direction, BigDecimal price, BigDecimal other,
			boolean better) {
		assertThat(direction.isBetter(price, other)).isEqualTo(better);
	}

}
