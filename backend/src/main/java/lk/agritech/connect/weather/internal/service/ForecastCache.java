package lk.agritech.connect.weather.internal.service;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

import lk.agritech.connect.weather.internal.domain.Forecast;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * What the weather module keeps in Valkey (Redis) for a short time (ATC-032):
 * <ul>
 * <li>a fast copy of each fresh forecast;</li>
 * <li>who is refreshing a place now, so many farmers opening the page together cause one
 * Open-Meteo call, not many (they see the saved forecast meanwhile; only a place that was
 * never saved can get several calls, once);</li>
 * <li>a short pause after a failed call;</li>
 * <li>how many map points each user asked for in the last hour (ATC-031).</li>
 * </ul>
 * The database stays the source of truth. When Valkey does not answer, everything here
 * acts as "nothing known", so the weather page keeps working, only slower.
 */
@Component
public class ForecastCache {

	/**
	 * After a Valkey error it is left alone for this long, so requests do not all wait.
	 */
	static final Duration SKIP_AFTER_ERROR = Duration.ofSeconds(30);

	/** Longer than one Open-Meteo call can take. Frees the place if the server stops. */
	static final Duration REFRESH_AT_MOST = Duration.ofSeconds(30);

	static final Duration PAUSE_AFTER_FAILURE = Duration.ofMinutes(1);

	/**
	 * Enough to try many places, too few to use up the calls we may make to the source.
	 */
	static final int MAP_POINTS_PER_HOUR = 30;

	/** Change the version when {@link Forecast} changes, so old copies are not read. */
	static final String PREFIX = "weather:v1:";

	private static final Logger log = LoggerFactory.getLogger(ForecastCache.class);

	private final StringRedisTemplate redis;

	private final JsonMapper json;

	/** {@link System#nanoTime()} of the last Valkey error, or {@code null}. */
	private volatile Long lastError;

	public ForecastCache(StringRedisTemplate redis, JsonMapper json) {
		this.redis = redis;
		this.json = json;
	}

	public Optional<Forecast> find(String gridKey) {
		String saved = ask(() -> this.redis.opsForValue().get(forecastKey(gridKey)));
		if (saved == null) {
			return Optional.empty();
		}
		try {
			return Optional.of(this.json.readValue(saved, Forecast.class));
		}
		catch (JacksonException ex) {
			log.warn("Cached forecast of {} cannot be read, using the database", gridKey);
			return Optional.empty();
		}
	}

	/**
	 * Keeps a copy for {@code keepFor}, the time the forecast is still fresh.
	 */
	public void put(String gridKey, Forecast forecast, Duration keepFor) {
		if (keepFor.toSeconds() < 1) {
			return;
		}
		String value = this.json.writeValueAsString(forecast);
		tell(() -> this.redis.opsForValue().set(forecastKey(gridKey), value, keepFor));
	}

	/**
	 * Claims the refresh of a place.
	 * @return {@code false} when another request is already refreshing it
	 */
	public boolean startRefresh(String gridKey) {
		return !Boolean.FALSE
			.equals(ask(() -> this.redis.opsForValue().setIfAbsent(refreshKey(gridKey), "1", REFRESH_AT_MOST)));
	}

	public void endRefresh(String gridKey) {
		tell(() -> this.redis.delete(refreshKey(gridKey)));
	}

	public void pause(String gridKey) {
		tell(() -> this.redis.opsForValue().set(pauseKey(gridKey), "1", PAUSE_AFTER_FAILURE));
	}

	public boolean isPaused(String gridKey) {
		return Boolean.TRUE.equals(ask(() -> this.redis.hasKey(pauseKey(gridKey))));
	}

	/**
	 * Counts one request for a point on the map.
	 * @return {@code false} when this user asked for too many in one hour. Without Valkey
	 * nothing is counted, and the answer is {@code true}
	 */
	public boolean allowMapPoint(long userId) {
		Long asked = ask(() -> {
			String key = mapPointsKey(userId);
			// The hour is set first, so a count can never stay for ever
			this.redis.opsForValue().setIfAbsent(key, "0", Duration.ofHours(1));
			Long count = this.redis.opsForValue().increment(key);
			if (count != null && count == 1) {
				this.redis.expire(key, Duration.ofHours(1));
			}
			return count;
		});
		return asked == null || asked <= MAP_POINTS_PER_HOUR;
	}

	private void tell(Runnable command) {
		ask(() -> {
			command.run();
			return null;
		});
	}

	/** The answer, or {@code null} when Valkey does not answer. */
	private <T> T ask(Supplier<T> command) {
		Long error = this.lastError;
		if (error != null && System.nanoTime() - error < SKIP_AFTER_ERROR.toNanos()) {
			return null;
		}
		try {
			T answer = command.get();
			this.lastError = null;
			return answer;
		}
		catch (DataAccessException ex) {
			this.lastError = System.nanoTime();
			log.warn("Valkey does not answer, weather works without its cache for now: {}", ex.getMessage());
			return null;
		}
	}

	static String forecastKey(String gridKey) {
		return PREFIX + "forecast:" + gridKey;
	}

	static String refreshKey(String gridKey) {
		return PREFIX + "refreshing:" + gridKey;
	}

	static String mapPointsKey(long userId) {
		return PREFIX + "map-points:" + userId;
	}

	static String pauseKey(String gridKey) {
		return PREFIX + "paused:" + gridKey;
	}

}
