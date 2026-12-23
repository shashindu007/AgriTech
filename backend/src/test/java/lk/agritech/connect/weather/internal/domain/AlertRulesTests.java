package lk.agritech.connect.weather.internal.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.stream.IntStream;

import lk.agritech.connect.weather.internal.domain.AlertRules.Risk;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** When a forecast is a risk for a crop (ATC-034). */
class AlertRulesTests {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

	private static final int BEANS = 7;

	@ParameterizedTest
	@CsvSource({ "0, NO", "49.9, NO", "50, YES", "50.00, YES", "50.1, YES", ", UNKNOWN" })
	void aValueFromTheThresholdOnIsARiskAndAMissingOneIsUnknown(BigDecimal rainMm, Risk risk) {
		assertThat(AlertRules.check(rule(null, null, AlertCondition.HEAVY_RAIN), day(TODAY, rainMm, null, null)))
			.isEqualTo(risk);
	}

	@Test
	void eachConditionLooksAtItsOwnValue() {
		ForecastDay day = day(TODAY, new BigDecimal("1"), new BigDecimal("60"), new BigDecimal("2"));

		assertThat(AlertRules.check(rule(null, null, AlertCondition.HEAVY_RAIN), day)).isEqualTo(Risk.NO);
		assertThat(AlertRules.check(rule(null, null, AlertCondition.HIGH_TEMP), day)).isEqualTo(Risk.YES);
		assertThat(AlertRules.check(rule(null, null, AlertCondition.STRONG_WIND), day)).isEqualTo(Risk.NO);
	}

	@ParameterizedTest
	@CsvSource({ ", , true", "7, , true", "8, , false", ", FLOWERING, true", ", GROWING, false", "7, FLOWERING, true",
			"8, FLOWERING, false" })
	void aRuleCanBeForOneCropOrStage(Integer cropId, String stage, boolean fits) {
		assertThat(AlertRules.fits(rule(cropId, stage, AlertCondition.HEAVY_RAIN), BEANS, "FLOWERING")).isEqualTo(fits);
	}

	@Test
	void onlyTodayAndTheNextTwoDaysCount() {
		var days = IntStream.rangeClosed(-1, 6).mapToObj((i) -> day(TODAY.plusDays(i), null, null, null)).toList();

		assertThat(AlertRules.daysToCheck(days, TODAY)).extracting(ForecastDay::date)
			.containsExactly(TODAY, TODAY.plusDays(1), TODAY.plusDays(2));
	}

	private static AlertRule rule(Integer cropId, String stage, AlertCondition condition) {
		return new AlertRule(1, cropId, stage, condition, new BigDecimal("50"));
	}

	private static ForecastDay day(LocalDate date, BigDecimal rainMm, BigDecimal tempMax, BigDecimal wind) {
		return new ForecastDay(date, null, tempMax, rainMm, null, wind, null);
	}

}
