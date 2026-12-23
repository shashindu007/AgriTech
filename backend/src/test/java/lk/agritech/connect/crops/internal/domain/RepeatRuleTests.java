package lk.agritech.connect.crops.internal.domain;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/** How a reminder repeats (ATC-036). Due at 6:00 am in Sri Lanka, which is 00:30 UTC. */
class RepeatRuleTests {

	private static final Instant DUE = Instant.parse("2026-12-22T00:30:00Z");

	private static final RepeatRule EVERY_3_DAYS = new RepeatRule(3, null);

	@ParameterizedTest
	@CsvSource({
			// done early, on time and a little late
			"2026-12-20T05:00:00Z, 2026-12-25T00:30:00Z", "2026-12-22T00:30:00Z, 2026-12-25T00:30:00Z",
			"2026-12-22T09:00:00Z, 2026-12-25T00:30:00Z", "2026-12-25T00:29:59Z, 2026-12-25T00:30:00Z",
			// exactly at the next time, and after five missed times
			"2026-12-25T00:30:00Z, 2026-12-28T00:30:00Z", "2027-01-07T00:00:00Z, 2027-01-09T00:30:00Z" })
	void theNextTimeKeepsTheScheduleAndIsInTheFuture(Instant now, Instant next) {
		assertThat(EVERY_3_DAYS.nextAfter(DUE, now)).contains(next);
	}

	@Test
	void theLastDayIsIncludedAndCountedInSriLanka() {
		// 00:30 on 26 December in Sri Lanka is still the 25th in UTC
		Instant due = Instant.parse("2026-12-24T19:00:00Z");
		assertThat(new RepeatRule(1, LocalDate.of(2026, 12, 26)).nextAfter(due, due)).isPresent();
		assertThat(new RepeatRule(1, LocalDate.of(2026, 12, 25)).nextAfter(due, due)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "FREQ=DAILY;INTERVAL=1", "FREQ=DAILY;INTERVAL=60;UNTIL=20270301" })
	void theSavedTextIsReadBack(String text) {
		assertThat(RepeatRule.parse(text).toText()).isEqualTo(text);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "FREQ=WEEKLY", "FREQ=DAILY;INTERVAL=0", "FREQ=DAILY;INTERVAL=61",
			"FREQ=DAILY;INTERVAL=3;UNTIL=2027" })
	void anUnknownRuleIsRefused(String text) {
		assertThatIllegalArgumentException().isThrownBy(() -> RepeatRule.parse(text));
	}

}
