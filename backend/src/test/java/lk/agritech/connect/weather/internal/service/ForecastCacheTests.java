package lk.agritech.connect.weather.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import lk.agritech.connect.weather.internal.domain.Forecast;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.json.JsonMapper;

/**
 * The weather page must keep working when Valkey is down or holds something unreadable
 * (ATC-032). The normal case runs with a real Valkey in {@code ForecastApiTests}.
 */
class ForecastCacheTests {

	private static final String KEY = "7.3,80.6";

	private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

	private final ForecastCache cache = new ForecastCache(this.redis, JsonMapper.builder().build());

	@Test
	void valkeyDownMeansNothingKnownAndIsAskedOnlyOnce() {
		given(this.redis.opsForValue()).willThrow(new RedisConnectionFailureException("down"));

		assertThat(this.cache.find(KEY)).isEmpty();
		assertThat(this.cache.isPaused(KEY)).isFalse();
		// The request may ask Open-Meteo itself
		assertThat(this.cache.startRefresh(KEY)).isTrue();
		this.cache.put(KEY, new Forecast(Instant.EPOCH, List.of()), Duration.ofHours(1));
		this.cache.pause(KEY);
		this.cache.endRefresh(KEY);

		verify(this.redis, times(1)).opsForValue();
	}

	@Test
	@SuppressWarnings("unchecked")
	void anUnreadableCopyIsIgnored() {
		ValueOperations<String, String> values = mock(ValueOperations.class);
		given(this.redis.opsForValue()).willReturn(values);
		given(values.get(ForecastCache.forecastKey(KEY))).willReturn("not json");

		assertThat(this.cache.find(KEY)).isEmpty();
	}

}
