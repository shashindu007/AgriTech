package lk.agritech.connect.crops.internal.domain;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Quantities and costs in crop records (ATC-019, ATC-020). */
class AmountsTests {

	@ParameterizedTest
	@ValueSource(strings = { "0.001", "1", "25.5", "999999999.999", "2.5000" })
	void acceptsQuantitiesThatFitTheDatabase(String quantity) {
		assertThat(Amounts.isValidQuantity(new BigDecimal(quantity))).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-1", "0.0001", "1000000000" })
	void rejectsInvalidQuantities(String quantity) {
		assertThat(Amounts.isValidQuantity(new BigDecimal(quantity))).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = { "0.01", "1500", "1500.50", "9999999999.99" })
	void acceptsCostsInRupeesAndCents(String amount) {
		assertThat(Amounts.isValidMoney(new BigDecimal(amount))).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-100", "10.005", "10000000000" })
	void rejectsInvalidCosts(String amount) {
		assertThat(Amounts.isValidMoney(new BigDecimal(amount))).isFalse();
	}

	@Test
	void aMissingAmountIsLeftToTheRequiredCheck() {
		assertThat(Amounts.isValidQuantity(null)).isTrue();
		assertThat(Amounts.isValidMoney(null)).isTrue();
	}

}
