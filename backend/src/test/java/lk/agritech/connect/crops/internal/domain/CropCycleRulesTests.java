package lk.agritech.connect.crops.internal.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

import lk.agritech.connect.shared.error.ConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;

/** Rules of a crop cycle (ATC-016, ATC-017). */
class CropCycleRulesTests {

	private static final LocalDate PLANTED = LocalDate.of(2026, 12, 1);

	@Test
	void theHarvestMayBeOnOrAfterThePlantingDate() {
		assertThat(CropCycleRules.harvestNotBeforePlanting(PLANTED, PLANTED)).isTrue();
		assertThat(CropCycleRules.harvestNotBeforePlanting(PLANTED, PLANTED.plusDays(90))).isTrue();
	}

	@Test
	void theHarvestCannotBeBeforeThePlantingDate() {
		assertThat(CropCycleRules.harvestNotBeforePlanting(PLANTED, PLANTED.minusDays(1))).isFalse();
	}

	@Test
	void aMissingDateIsLeftToTheRequiredCheck() {
		assertThat(CropCycleRules.harvestNotBeforePlanting(null, PLANTED)).isTrue();
		assertThat(CropCycleRules.harvestNotBeforePlanting(PLANTED, null)).isTrue();
	}

	@Test
	void aPlannedQuantityNeedsAUnit() {
		assertThat(CropCycleRules.quantityHasUnit(new BigDecimal("500"), null)).isFalse();
		assertThat(CropCycleRules.quantityHasUnit(new BigDecimal("500"), (short) 1)).isTrue();
	}

	@Test
	void noPlannedQuantityNeedsNoUnit() {
		assertThat(CropCycleRules.quantityHasUnit(null, null)).isTrue();
	}

	@Test
	void theCompletedStageMovesTheCycleToHistory() {
		assertThat(CropCycleRules.statusAfter(CropStage.COMPLETED)).isEqualTo(CycleStatus.COMPLETED);
	}

	@ParameterizedTest
	@EnumSource(names = "COMPLETED", mode = Mode.EXCLUDE)
	void otherStagesKeepTheCycleActive(CropStage stage) {
		assertThat(CropCycleRules.statusAfter(stage)).isEqualTo(CycleStatus.ACTIVE);
	}

	@Test
	void anActiveCropOnARemovedPlotIsShownAsAbandoned() {
		assertThat(CropCycleRules.shownStatus(CycleStatus.ACTIVE, true)).isEqualTo(CycleStatus.ABANDONED);
		assertThat(CropCycleRules.shownStatus(CycleStatus.COMPLETED, true)).isEqualTo(CycleStatus.COMPLETED);
		assertThat(CropCycleRules.shownStatus(CycleStatus.ACTIVE, false)).isEqualTo(CycleStatus.ACTIVE);
	}

	@Test
	void anActiveCycleCanChangeStage() {
		assertThatNoException().isThrownBy(() -> CropCycleRules.checkStageCanChange(CycleStatus.ACTIVE));
	}

	@ParameterizedTest
	@EnumSource(names = "ACTIVE", mode = Mode.EXCLUDE)
	void aFinishedCycleCannotChangeStage(CycleStatus status) {
		assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> CropCycleRules.checkStageCanChange(status))
			.withMessageContaining("finished");
	}

}
