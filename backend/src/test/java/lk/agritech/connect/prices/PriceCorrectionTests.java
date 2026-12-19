package lk.agritech.connect.prices;

import java.math.BigDecimal;

import lk.agritech.connect.prices.internal.domain.PriceCorrection;
import lk.agritech.connect.prices.internal.domain.PriceImportRules;
import lk.agritech.connect.prices.internal.domain.RowProblem;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The plain rules of a price correction (ATC-051), without a database: when two sets of
 * values are the same, and the price checks a correction shares with a price file.
 */
class PriceCorrectionTests {

	@Test
	void theSamePricesWrittenDifferentlyAreTheSame() {
		PriceCorrection.Values saved = values("KG", "360.00", null, "380.00");

		assertThat(saved.sameAs(values("KG", "360", null, "380"))).isTrue();
		assertThat(saved.sameAs(values("KG", "360", "400", "380"))).isFalse();
		assertThat(saved.sameAs(values("G", "360", null, "380"))).isFalse();
	}

	@Test
	void checkPricesUsesTheRulesOfAFile() {
		assertThat(PriceImportRules.checkPrices("360", "400", "380").errors()).isEmpty();
		assertThat(PriceImportRules.checkPrices("", "", "0").errors()).extracting((error) -> error.problem())
			.containsExactly(RowProblem.PRICE_NOT_ABOVE_ZERO);
		assertThat(PriceImportRules.checkPrices("400", "360", "").errors()).extracting((error) -> error.problem())
			.containsExactly(RowProblem.MIN_ABOVE_MAX);
		assertThat(PriceImportRules.checkPrices("", "", "").errors()).extracting((error) -> error.problem())
			.containsExactly(RowProblem.NO_PRICE);
	}

	@Test
	void checkedPricesAreNumbers() {
		PriceImportRules.CheckedPrices prices = PriceImportRules.checkPrices(" 360 ", "", "380.50");

		assertThat(prices.min()).isEqualByComparingTo("360");
		assertThat(prices.max()).isNull();
		assertThat(prices.avg()).isEqualByComparingTo("380.50");
	}

	private static PriceCorrection.Values values(String unit, String min, String max, String avg) {
		return new PriceCorrection.Values(unit, decimal(min), decimal(max), decimal(avg));
	}

	private static BigDecimal decimal(String value) {
		return (value != null) ? new BigDecimal(value) : null;
	}

}
