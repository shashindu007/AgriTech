package lk.agritech.connect.weather.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/** Which places share a forecast, and what leaves our server (ATC-031). */
class WeatherPointTests {

	@Test
	void smallPlotsBesideEachOtherShareAForecast() {
		// About 8 m apart: the size of a plot of 3 perches
		assertThat(near("7.291700", "80.641700").gridKey()).isEqualTo(near("7.291772", "80.641700").gridKey());
	}

	@Test
	void hillsAFewKilometresApartDoNot() {
		// 1,865 m and 2,220 m high, in the same square of 11 km
		assertThat(near("6.9708", "80.7829").gridKey()).isNotEqualTo(near("6.9999", "80.7600").gridKey());
	}

	@Test
	void theExactPlaceIsRoundedToAbout100Metres() {
		assertThat(near("7.291749", "80.641651"))
			.isEqualTo(new WeatherPoint(new BigDecimal("7.292"), new BigDecimal("80.642")));
	}

	private static WeatherPoint near(String latitude, String longitude) {
		return WeatherPoint.near(new BigDecimal(latitude), new BigDecimal(longitude));
	}

}
