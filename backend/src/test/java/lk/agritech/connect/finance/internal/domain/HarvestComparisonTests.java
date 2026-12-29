package lk.agritech.connect.finance.internal.domain;

import java.math.BigDecimal;

import lk.agritech.connect.crops.CropYield;
import lk.agritech.connect.finance.internal.domain.HarvestComparison.State;
import lk.agritech.connect.shared.masterdata.TranslatedNames;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** The expected harvest next to the actual one (ATC-029). */
class HarvestComparisonTests {

	private static final TranslatedNames KILOGRAM = new TranslatedNames("Kilogram", "කිලෝග්‍රෑම්", null);

	@ParameterizedTest
	@CsvSource({ "500, 380, -120", "500, 500.000, 0", "500, 612.5, 112.5", "3, 0.001, -2.999" })
	void saysHowMuchMoreOrLessItIs(String expected, String harvested, String difference) {
		HarvestComparison comparison = compare(expected, 1, 0, harvested);

		assertThat(comparison.state()).isEqualTo(State.COMPARED);
		assertThat(comparison.difference()).isEqualByComparingTo(difference);
	}

	@Test
	void hasNoNumbersWhenSomethingIsMissing() {
		assertThat(compare(null, 2, 0, null)).isEqualTo(new HarvestComparison(State.NO_EXPECTATION, null));
		assertThat(compare("500", 0, 0, "0")).isEqualTo(new HarvestComparison(State.NO_HARVEST, null));
	}

	@Test
	void aPartOfTheHarvestIsNeverShownAsAllOfIt() {
		// 100 kg and also some pieces: 100 of 500 kg would be wrong
		assertThat(compare("500", 2, 1, "100")).isEqualTo(new HarvestComparison(State.DIFFERENT_UNITS, null));
	}

	private static HarvestComparison compare(String expected, int harvests, int otherUnit, String harvested) {
		return HarvestComparison.of(new CropYield(1, decimal(expected), (expected != null) ? KILOGRAM : null, harvests,
				otherUnit, decimal(harvested), BigDecimal.ZERO));
	}

	private static BigDecimal decimal(String number) {
		return (number != null) ? new BigDecimal(number) : null;
	}

}
