package lk.agritech.connect.crops.internal.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.shared.error.InvalidField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;

import static org.assertj.core.api.Assertions.assertThat;

/** Which reminders a farmer can save (ATC-036). */
class ReminderRulesTests {

	private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

	private static final Instant TOMORROW = NOW.plus(Duration.ofDays(1));

	@ParameterizedTest
	@EnumSource(mode = Mode.EXCLUDE, names = "OTHER")
	void farmWorkNeedsACropOrPlotButNoTitle(ReminderType type) {
		assertThat(ReminderRules.checkTask(type, null, 1L, null)).isEmpty();
		assertThat(ReminderRules.checkTask(type, null, null, 1L)).isEmpty();
		assertThat(fields(ReminderRules.checkTask(type, "Title", null, null))).containsExactly("plotId");
	}

	@Test
	void otherWorkNeedsATitleButNoPlace() {
		assertThat(ReminderRules.checkTask(ReminderType.OTHER, "Buy seeds", null, null)).isEmpty();
		assertThat(fields(ReminderRules.checkTask(ReminderType.OTHER, null, null, null))).containsExactly("title");
	}

	@Test
	void aCropAndAPlotTogetherAreRefused() {
		assertThat(fields(ReminderRules.checkTask(ReminderType.WATERING, null, 1L, 1L))).containsExactly("plotId");
	}

	@Test
	void theTimeIsInTheFutureAndInTheNextTwoYears() {
		assertThat(timeProblems(NOW, null)).containsExactly("dueAt");
		assertThat(timeProblems(NOW.plusSeconds(60), null)).isEmpty();
		assertThat(timeProblems(NOW.plus(Duration.ofDays(730)), null)).isEmpty();
		assertThat(timeProblems(NOW.plus(Duration.ofDays(731)), null)).containsExactly("dueAt");
	}

	@Test
	void aLateReminderMayKeepItsTimeButNotMoveToAnotherPastTime() {
		Instant yesterday = NOW.minus(Duration.ofDays(1));
		assertThat(timeProblems(yesterday, yesterday)).isEmpty();
		assertThat(timeProblems(yesterday.plusSeconds(60), yesterday)).containsExactly("dueAt");
	}

	@Test
	void theLastDayNeedsARepeatAndIsNotBeforeTheReminder() {
		LocalDate day = ReminderRules.dayOf(TOMORROW);
		assertThat(fields(ReminderRules.checkTimes(TOMORROW, null, null, day, NOW))).containsExactly("repeatUntil");
		assertThat(fields(ReminderRules.checkTimes(TOMORROW, null, 3, day.minusDays(1), NOW)))
			.containsExactly("repeatUntil");
		assertThat(ReminderRules.checkTimes(TOMORROW, null, 3, day, NOW)).isEmpty();
	}

	@Test
	void theLastDayIsInTheNextTenYears() {
		LocalDate furthest = ReminderRules.dayOf(NOW).plusDays(3650);
		assertThat(ReminderRules.checkTimes(TOMORROW, null, 3, furthest, NOW)).isEmpty();
		assertThat(fields(ReminderRules.checkTimes(TOMORROW, null, 3, furthest.plusDays(1), NOW)))
			.containsExactly("repeatUntil");
	}

	private static List<String> timeProblems(Instant dueAt, Instant saved) {
		return fields(ReminderRules.checkTimes(dueAt, saved, null, null, NOW));
	}

	private static List<String> fields(List<InvalidField> problems) {
		return problems.stream().map(InvalidField::field).toList();
	}

}
