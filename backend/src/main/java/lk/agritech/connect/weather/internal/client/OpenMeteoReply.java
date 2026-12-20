package lk.agritech.connect.weather.internal.client;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * The part of Open-Meteo's {@code /v1/forecast} answer that we use. Each list has one
 * entry per day, in the order of {@code time}; an entry is {@code null} when there is no
 * value.
 */
record OpenMeteoReply(Daily daily) {

	record Daily(List<LocalDate> time, @JsonProperty("temperature_2m_min") List<BigDecimal> tempMin,
			@JsonProperty("temperature_2m_max") List<BigDecimal> tempMax,
			@JsonProperty("precipitation_sum") List<BigDecimal> rain,
			@JsonProperty("precipitation_probability_max") List<BigDecimal> rainProbability,
			@JsonProperty("wind_speed_10m_max") List<BigDecimal> wind,
			@JsonProperty("relative_humidity_2m_mean") List<BigDecimal> humidity) {

	}

}
