package lk.agritech.connect.guidance.internal.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.shared.error.InvalidField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** When an announcement is shown and which days are accepted (ATC-095). */
class AnnouncementRulesTests {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

	@ParameterizedTest
	@CsvSource({ "2026-12-26, 2026-12-30, false, PLANNED", "2026-12-25, 2026-12-25, false, SHOWN",
			"2026-12-01, 2026-12-25, false, SHOWN", "2026-12-01, 2026-12-24, false, OVER",
			"2026-12-01, 2026-12-30, true, OVER", "2026-12-26, 2026-12-30, true, OVER" })
	void theStateFollowsFromTheDays(LocalDate startsOn, LocalDate endsOn, boolean ended, AnnouncementState state) {
		assertThat(AnnouncementRules.state(startsOn, endsOn, ended, TODAY)).isEqualTo(state);
	}

	@ParameterizedTest
	@CsvSource({ "2026-12-25, 2026-12-25,", "2026-12-25, 2027-12-25,", "2026-12-24, 2026-12-30, startsOn",
			"2026-12-26, 2026-12-25, endsOn", "2026-12-25, 2027-12-26, endsOn", "2026-12-25, 2062-12-30, endsOn" })
	void aNewOneStartsTodayOrLaterAndLastsAtMostAYear(LocalDate startsOn, LocalDate endsOn, String wrongField) {
		assertThat(fields(AnnouncementRules.checkDays(startsOn, endsOn, null, TODAY)))
			.isEqualTo((wrongField != null) ? List.of(wrongField) : List.of());
	}

	@Test
	void aCorrectionKeepsAPastFirstDayButCannotChooseAnotherOne() {
		LocalDate start = TODAY.minusDays(5);

		assertThat(AnnouncementRules.checkDays(start, TODAY.plusDays(1), start, TODAY)).isEmpty();
		assertThat(fields(AnnouncementRules.checkDays(start.minusDays(1), TODAY.plusDays(1), start, TODAY)))
			.containsExactly("startsOn");
		assertThat(fields(AnnouncementRules.checkDays(start, TODAY.minusDays(1), start, TODAY)))
			.containsExactly("endsOn");
	}

	@Test
	void theDayChangesAtMidnightInSriLanka() {
		assertThat(AnnouncementRules.dayOf(Instant.parse("2026-12-24T18:29:59Z"))).isEqualTo("2026-12-24");
		assertThat(AnnouncementRules.dayOf(Instant.parse("2026-12-24T18:30:00Z"))).isEqualTo("2026-12-25");
	}

	private static List<String> fields(List<InvalidField> invalid) {
		return invalid.stream().map(InvalidField::field).toList();
	}

}
