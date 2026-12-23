package lk.agritech.connect.crops.internal.domain;

import java.time.LocalDate;

import lk.agritech.connect.shared.error.InvalidField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class TimelineRulesTests {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);

	@Test
	void oneDayAnd100DaysAreFine() {
		assertThat(TimelineRules.checkDays(TODAY, TODAY)).isEmpty();
		assertThat(TimelineRules.checkDays(TODAY, TODAY.plusDays(99))).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({ "2026-12-24, 2026-12-23, to", "2026-12-24, 2027-04-03, to", "1999-12-31, 2000-01-01, from",
			"2100-12-31, 2101-01-01, to", "+12026-01-01, +12026-01-02, from" })
	void otherDaysAreRefused(LocalDate from, LocalDate to, String field) {
		assertThat(TimelineRules.checkDays(from, to)).extracting(InvalidField::field).containsExactly(field);
	}

	@Test
	void aFinishedCropHasNoPlansFromTodayOn() {
		assertThat(TimelineRules.showsPlannedDate(TODAY.plusDays(9), CycleStatus.ACTIVE, TODAY)).isTrue();
		assertThat(TimelineRules.showsPlannedDate(TODAY.minusDays(1), CycleStatus.COMPLETED, TODAY)).isTrue();
		assertThat(TimelineRules.showsPlannedDate(TODAY, CycleStatus.COMPLETED, TODAY)).isFalse();
		assertThat(TimelineRules.showsPlannedDate(TODAY.plusDays(9), CycleStatus.ABANDONED, TODAY)).isFalse();
	}

}
