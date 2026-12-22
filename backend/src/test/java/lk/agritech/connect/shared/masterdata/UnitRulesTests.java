package lk.agritech.connect.shared.masterdata;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class UnitRulesTests {

	@ParameterizedTest
	@ValueSource(strings = { "1", "40", "100", "12.000" })
	void piecesAreWholeNumbers(String quantity) {
		assertThat(UnitRules.quantityFits(new BigDecimal(quantity), "COUNT")).isTrue();
	}

	@Test
	void aPartOfAPieceDoesNotFit() {
		assertThat(UnitRules.quantityFits(new BigDecimal("1.5"), "COUNT")).isFalse();
	}

	@Test
	void aWeightCanHaveDecimals() {
		assertThat(UnitRules.quantityFits(new BigDecimal("1.5"), "WEIGHT")).isTrue();
	}

	@Test
	void aMissingQuantityPasses() {
		assertThat(UnitRules.quantityFits(null, "COUNT")).isTrue();
	}

}
