package lk.agritech.connect.weather.internal.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The forecast for one calendar day in Sri Lanka. A value the source does not give is
 * {@code null}, never 0.
 *
 * @param date the day
 * @param tempMinC lowest temperature in °C
 * @param tempMaxC highest temperature in °C
 * @param rainMm total rain in mm
 * @param rainProbabilityPct highest chance of rain in %
 * @param windKmh strongest wind in km/h
 * @param humidityPct average humidity in %
 */
public record ForecastDay(LocalDate date, BigDecimal tempMinC, BigDecimal tempMaxC, BigDecimal rainMm,
		Integer rainProbabilityPct, BigDecimal windKmh, Integer humidityPct) {

}
