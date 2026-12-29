package lk.agritech.connect.weather.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.weather.internal.domain.Forecast;
import lk.agritech.connect.weather.internal.domain.ForecastDay;
import lk.agritech.connect.weather.internal.domain.ForecastRules;

/**
 * The weather forecast of one place (ATC-032): a district's main town, a plot or a point
 * on the map (ATC-031).
 */
@Schema(description = "Daily weather forecast for one place. An estimate, not a certainty. "
		+ "A value the source does not give is empty: show it as not available, never as 0.")
public record ForecastResponse(@Schema(nullable = true,
		description = "The district asked for, or the one of the plot. Empty for a map point.") Integer districtId,
		ForecastPlace place,
		@Schema(description = "Where the forecast comes from.", example = "OPEN_METEO") String source,
		@Schema(description = "When we got this forecast from the source.") Instant fetchedAt,
		@Schema(description = "True when a newer forecast could not be loaded: show this one as old.") boolean stale,
		@Schema(description = "One entry per calendar day in Sri Lanka, today first.") List<Day> days) {

	public static ForecastResponse of(Integer districtId, ForecastPlace place, Forecast forecast, boolean stale) {
		List<Day> days = forecast.days()
			.stream()
			.map((day) -> new Day(day.date(), day.tempMinC(), day.tempMaxC(), day.rainMm(), day.rainProbabilityPct(),
					day.windKmh(), day.humidityPct()))
			.toList();
		return new ForecastResponse(districtId, place, ForecastRules.SOURCE, forecast.fetchedAt(), stale, days);
	}

	/** Named in the API docs, so it never clashes with another "Day". */
	@Schema(name = "ForecastDay")
	public record Day(LocalDate date, @Schema(description = "Lowest temperature in °C.") BigDecimal tempMinC,
			@Schema(description = "Highest temperature in °C.") BigDecimal tempMaxC,
			@Schema(description = "Total rain of the day in mm.") BigDecimal rainMm,
			@Schema(description = "Highest chance of rain in the day, in %.") Integer rainProbabilityPct,
			@Schema(description = "Strongest wind of the day in km/h.") BigDecimal windKmh,
			@Schema(description = "Average humidity of the day in %.") Integer humidityPct) {

		public ForecastDay toForecastDay() {
			return new ForecastDay(this.date, this.tempMinC, this.tempMaxC, this.rainMm, this.rainProbabilityPct,
					this.windKmh, this.humidityPct);
		}

	}

}
