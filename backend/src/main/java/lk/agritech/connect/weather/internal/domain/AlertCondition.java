package lk.agritech.connect.weather.internal.domain;

import java.math.BigDecimal;
import java.util.function.Function;

/**
 * What an alert rule looks at (ATC-034). The names are saved in
 * {@code weather_alert_rules.condition}.
 */
public enum AlertCondition {

	/** Total rain of the day in mm. */
	HEAVY_RAIN(ForecastDay::rainMm),

	/** Highest temperature of the day in °C. */
	HIGH_TEMP(ForecastDay::tempMaxC),

	/** Strongest wind of the day in km/h. */
	STRONG_WIND(ForecastDay::windKmh);

	private final Function<ForecastDay, BigDecimal> value;

	AlertCondition(Function<ForecastDay, BigDecimal> value) {
		this.value = value;
	}

	/** The value of this day, or {@code null} when the source did not give it. */
	public BigDecimal valueOn(ForecastDay day) {
		return this.value.apply(day);
	}

}
