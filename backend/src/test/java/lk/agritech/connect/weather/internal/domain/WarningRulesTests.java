package lk.agritech.connect.weather.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import lk.agritech.connect.shared.error.InvalidField;
import org.junit.jupiter.api.Test;

/**
 * When a warning is shown and which times are accepted (ATC-035). Made-up warnings only.
 */
class WarningRulesTests {

	private static final Instant NOW = Instant.parse("2026-12-22T06:00:00Z");

	private static final Duration HOUR = Duration.ofHours(1);

	private static final Duration SECOND = Duration.ofSeconds(1);

	@Test
	void isShownFromItsIssueTimeUntilJustBeforeItsEnd() {
		Instant end = NOW.plus(HOUR);

		assertThat(WarningRules.isActive(NOW, end, NOW.minus(SECOND))).isFalse();
		assertThat(WarningRules.isActive(NOW, end, NOW)).isTrue();
		assertThat(WarningRules.isActive(NOW, end, end.minus(SECOND))).isTrue();
		assertThat(WarningRules.isActive(NOW, end, end)).isFalse();
	}

	@Test
	void acceptsAWarningIssuedNowThatEndsLater() {
		assertThat(WarningRules.checkTimes(content(NOW, NOW.plus(SECOND)), NOW)).isEmpty();
	}

	@Test
	void refusesAnIssueTimeInTheFuture() {
		assertThat(WarningRules.checkTimes(content(NOW.plus(SECOND), NOW.plus(HOUR)), NOW))
			.extracting(InvalidField::field)
			.containsExactly("issuedAt");
	}

	@Test
	void refusesAnEndThatIsNotAfterTheIssueTime() {
		assertThat(WarningRules.checkTimes(content(NOW, NOW), NOW))
			.containsExactly(new InvalidField("validUntil", "The end time must be after the issue time."));
	}

	@Test
	void refusesAWarningThatIsAlreadyOver() {
		assertThat(WarningRules.checkTimes(content(NOW.minus(HOUR), NOW), NOW))
			.containsExactly(new InvalidField("validUntil", "The end time must be in the future."));
	}

	@Test
	void contentIsCleanedSoEqualWarningsAreEqual() {
		WarningContent typed = new WarningContent(WarningSeverity.WATCH, " Rain ", "වැසි", "Heavy rain\n", "තද වැසි",
				"  ", NOW.plusMillis(5), NOW.plus(HOUR), List.of(6, 4, 6));

		assertThat(typed).isEqualTo(new WarningContent(WarningSeverity.WATCH, "Rain", "වැසි", "Heavy rain", "තද වැසි",
				null, NOW, NOW.plus(HOUR), List.of(4, 6)));
	}

	private static WarningContent content(Instant issuedAt, Instant validUntil) {
		return new WarningContent(WarningSeverity.WARNING, "Rain", "වැසි", "Heavy rain", "තද වැසි", null, issuedAt,
				validUntil, List.of(4));
	}

}
