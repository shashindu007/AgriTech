package lk.agritech.connect.weather.internal.domain;

import java.time.Instant;
import java.util.List;

/**
 * A forecast for one place, as we got it from the source.
 *
 * @param fetchedAt when we got it
 * @param days one entry per day, earliest first
 */
public record Forecast(Instant fetchedAt, List<ForecastDay> days) {

}
