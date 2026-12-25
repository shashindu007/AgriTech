package lk.agritech.connect.marketplace.internal.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** The total and the last day of an offer (ATC-063). */
class OfferRulesTests {

	@ParameterizedTest
	@CsvSource({ "150, 100, 15000.00", "150.50, 2.5, 376.25", "0.01, 0.5, 0.01", "0.01, 0.499, 0.00",
			"33.33, 0.333, 11.10" })
	void theTotalIsRoundedToCents(BigDecimal price, BigDecimal quantity, BigDecimal total) {
		assertThat(OfferRules.total(price, quantity)).isEqualTo(total);
	}

	@ParameterizedTest
	@CsvSource({ "0.00, false", "0.01, true", "9999999999.99, true", "10000000000.00, false" })
	void theTotalFitsTheDatabase(BigDecimal total, boolean fits) {
		assertThat(OfferRules.totalFits(total)).isEqualTo(fits);
	}

	@ParameterizedTest
	@CsvSource({ "2026-12-23, false", "2026-12-24, true", "2027-01-23, true", "2027-01-24, false" })
	void theLastDayIsTodayToThirtyDaysFromNow(LocalDate lastDay, boolean fits) {
		assertThat(OfferRules.lastDayFits(lastDay, Instant.parse("2026-12-24T06:00:00Z"))).isEqualTo(fits);
	}

	@Test
	void todayIsTheDayInSriLanka() {
		// 19:00 UTC on the 23rd is already 00:30 on the 24th in Sri Lanka
		Instant now = Instant.parse("2026-12-23T19:00:00Z");

		assertThat(OfferRules.lastDayFits(LocalDate.parse("2026-12-23"), now)).isFalse();
		assertThat(OfferRules.lastDayFits(LocalDate.parse("2026-12-24"), now)).isTrue();
	}

	@Test
	void theOfferIsOpenUntilTheEndOfTheLastDay() {
		assertThat(OfferRules.endOf(LocalDate.parse("2026-12-31"))).isEqualTo(Instant.parse("2026-12-31T18:29:59Z"));
	}

	@Test
	void theEndOfTodayIsTheEndOfTheDayInSriLanka() {
		// 23:59 on the 23rd in Sri Lanka, and one minute later it is the 24th
		assertThat(OfferRules.endOfToday(Instant.parse("2026-12-23T18:29:00Z")))
			.isEqualTo(Instant.parse("2026-12-23T18:29:59Z"));
		assertThat(OfferRules.endOfToday(Instant.parse("2026-12-23T18:30:00Z")))
			.isEqualTo(Instant.parse("2026-12-24T18:29:59Z"));
	}

}
