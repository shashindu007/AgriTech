package lk.agritech.connect.weather.internal.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * When a saved forecast is new enough, and which of its days are still useful (ATC-032).
 */
public final class ForecastRules {

	/** Forecast days are calendar days in Sri Lanka. */
	public static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	/** The only source in Release 1. */
	public static final String SOURCE = "OPEN_METEO";

	/** Days to ask for, today included. */
	public static final int DAYS = 7;

	/** A saved forecast is used without asking the source again for this long. */
	public static final Duration FRESH_FOR = Duration.ofHours(3);

	private ForecastRules() {
	}

	public static boolean isFresh(Forecast forecast, Instant now) {
		return now.isBefore(forecast.fetchedAt().plus(FRESH_FOR));
	}

	/** The same forecast without the days that are already over. */
	public static Forecast fromToday(Forecast forecast, Instant now) {
		LocalDate today = LocalDate.ofInstant(now, SRI_LANKA);
		return new Forecast(forecast.fetchedAt(),
				forecast.days().stream().filter((day) -> !day.date().isBefore(today)).toList());
	}

}
