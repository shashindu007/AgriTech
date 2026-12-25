package lk.agritech.connect.farms.internal.domain;

import java.math.BigDecimal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Area conversion to square metres, with the factors of the units table. */
class AreaRulesTests {

	@ParameterizedTest
	@CsvSource({ "1, 4046.86, 4046.86", "2.5, 4046.86, 10117.15", "0.125, 4046.86, 505.86", "20, 25.292875, 505.86",
			"160, 25.292875, 4046.86", "1, 10000, 10000.00", "0.001, 25.292875, 0.03" })
	void convertsAndRoundsToTwoDecimals(String value, String factor, String squareMetres) {
		assertThat(AreaRules.toSquareMetres(new BigDecimal(value), new BigDecimal(factor)))
			.isEqualTo(new BigDecimal(squareMetres));
	}

}
