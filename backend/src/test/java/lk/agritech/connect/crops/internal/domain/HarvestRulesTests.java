package lk.agritech.connect.crops.internal.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

import lk.agritech.connect.shared.error.ConflictException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;

/** Rules of an actual harvest (ATC-022). */
class HarvestRulesTests {

	private static final LocalDate PLANTED = LocalDate.of(2026, 9, 1);

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);

	private static BigDecimal kg(String value) {
		return new BigDecimal(value);
	}

	@Test
	void theHarvestDateIsBetweenPlantingAndToday() {
		assertThat(HarvestRules.dateFits(PLANTED, PLANTED, TODAY)).isTrue();
		assertThat(HarvestRules.dateFits(TODAY, PLANTED, TODAY)).isTrue();
		assertThat(HarvestRules.dateFits(PLANTED.minusDays(1), PLANTED, TODAY)).isFalse();
		assertThat(HarvestRules.dateFits(TODAY.plusDays(1), PLANTED, TODAY)).isFalse();
	}

	@Test
	void aMissingDateIsLeftToTheRequiredCheck() {
		assertThat(HarvestRules.dateFits(null, PLANTED, TODAY)).isTrue();
	}

	@Test
	void aLossIsOptionalAndCanBeTheWholeHarvest() {
		assertThat(HarvestRules.lossFits(kg("100"), null)).isTrue();
		assertThat(HarvestRules.lossFits(kg("100"), kg("12.5"))).isTrue();
		assertThat(HarvestRules.lossFits(kg("100"), kg("100"))).isTrue();
	}

	@Test
	void aLossCannotBeMoreThanTheHarvestOrInvalid() {
		assertThat(HarvestRules.lossFits(kg("100"), kg("100.001"))).isFalse();
		assertThat(HarvestRules.lossFits(kg("100"), kg("0"))).isFalse();
		assertThat(HarvestRules.lossFits(kg("100"), kg("-1"))).isFalse();
	}

	@Test
	void theAvailableQuantityLeavesOutLossAndListings() {
		assertThat(HarvestRules.available(kg("100"), kg("10"), kg("30"))).isEqualByComparingTo("60");
		assertThat(HarvestRules.available(kg("100"), null, kg("0"))).isEqualByComparingTo("100");
	}

	@Test
	void aChangeThatStillCoversTheListingsIsAllowed() {
		assertThatNoException().isThrownBy(() -> HarvestRules.checkCoversCommitted(kg("80"), kg("20"), kg("60")));
	}

	@Test
	void aChangeBelowWhatIsListedIsRefused() {
		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> HarvestRules.checkCoversCommitted(kg("80"), kg("30"), kg("60")))
			.withMessageStartingWith("60 of this harvest is already in listings");
	}

	@Test
	void weightsAreTurnedIntoKilograms() {
		assertThat(HarvestRules.toKilograms(kg("2.5"), "WEIGHT", kg("1000"))).isEqualByComparingTo("2500");
		assertThat(HarvestRules.toKilograms(kg("750"), "WEIGHT", kg("0.001"))).isEqualByComparingTo("0.75");
	}

	@Test
	void aCountHasNoKilograms() {
		assertThat(HarvestRules.toKilograms(kg("40"), "COUNT", kg("1"))).isNull();
	}

}
