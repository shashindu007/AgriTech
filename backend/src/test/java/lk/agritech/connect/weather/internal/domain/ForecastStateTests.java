package lk.agritech.connect.weather.internal.domain;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** When the saved forecast of a district is a problem (ATC-094). */
class ForecastStateTests {

	private static final Instant NOW = Instant.parse("2026-12-24T06:00:00Z");

	@ParameterizedTest
	@CsvSource({ "PT0S, OK", "PT4H, OK", "PT6H, OK", "PT6H1S, LATE", "PT72H, LATE" })
	void aForecastIsLateAfter6Hours(Duration age, ForecastState state) {
		assertThat(ForecastState.of(NOW.minus(age), true, NOW)).isEqualTo(state);
	}

	@Test
	void aDistrictWithCropsNeedsAForecast() {
		assertThat(ForecastState.of(null, true, NOW)).isEqualTo(ForecastState.NO_DATA);
	}

	@Test
	void aDistrictWithoutCropsIsNeverAProblem() {
		assertThat(ForecastState.of(null, false, NOW)).isEqualTo(ForecastState.NOT_IN_USE);
		assertThat(ForecastState.of(NOW.minus(Duration.ofDays(30)), false, NOW)).isEqualTo(ForecastState.NOT_IN_USE);
	}

}
