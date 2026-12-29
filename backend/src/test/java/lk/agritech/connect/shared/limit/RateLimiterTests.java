package lk.agritech.connect.shared.limit;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.lettuce.core.RedisConnectionException;
import io.lettuce.core.RedisException;
import lk.agritech.connect.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/** Counting in a real Valkey (ATC-100). */
@IntegrationTest
class RateLimiterTests {

	private static final String WHAT = "test-limit";

	private static final String WHO = "203.0.113.7";

	private static final Limit THREE = new Limit(3, Duration.ofMinutes(1));

	private static final Duration CONNECT_TIME = Duration.ofMillis(500);

	@Autowired
	private RateLimiter limiter;

	@Autowired
	private StringRedisTemplate redis;

	@Autowired
	private LettuceConnectionFactory connections;

	@AfterEach
	void cleanUp() {
		LimitCounts.clear(this.limiter, this.redis, WHAT);
	}

	@Test
	void saysHowLongToWait() {
		for (int i = 0; i < 3; i++) {
			assertThat(this.limiter.count(WHAT, WHO, THREE)).isZero();
		}

		// One more every 20 seconds
		assertThat(this.limiter.count(WHAT, WHO, THREE)).isBetween(Duration.ofSeconds(15), Duration.ofSeconds(20));
		assertThat(this.limiter.count(WHAT, "203.0.113.8", THREE)).isZero();

		this.limiter.forget(WHAT, WHO);
		assertThat(this.limiter.count(WHAT, WHO, THREE)).isZero();
	}

	@Test
	void keepsNoAddressAndDeletesOldCounts() {
		this.limiter.count(WHAT, WHO, THREE);

		assertThat(counts()).hasSize(1).noneMatch((key) -> key.contains(WHO));
		counts().forEach((key) -> assertThat(this.redis.getExpire(key)).isBetween(1L, 180L));
	}

	/**
	 * Spring stops and starts the connection, for example when it pauses a test
	 * application that is not in use. The limiter has to use the new client, or every
	 * count stays on this server and is never shared.
	 */
	@Test
	void keepsCountingInValkeyAfterTheConnectionWasRestarted() {
		this.limiter.count(WHAT, WHO, THREE);
		this.connections.stop();
		this.connections.start();

		this.limiter.count(WHAT, WHO, THREE);
		this.limiter.count(WHAT, WHO, THREE);
		assertThat(this.limiter.count(WHAT, WHO, THREE)).isPositive();

		// Gone in Valkey means gone: nothing was counted on this server
		this.redis.delete(counts());
		assertThat(this.limiter.count(WHAT, WHO, THREE)).isZero();
	}

	/**
	 * A connection that failed is not used again, whatever the reason: the next try makes
	 * a new one.
	 */
	@Test
	void makesANewConnectionAfterAnError() {
		AtomicInteger connected = new AtomicInteger();
		RateLimiter failing = new RateLimiter(() -> {
			connected.incrementAndGet();
			return closedConnection();
		});

		failing.count(WHAT, WHO, THREE);
		failing.count(WHAT, WHO, THREE);
		// Valkey is left alone for a while, and this server counts
		assertThat(connected).hasValue(1);

		failing.startAgain();
		failing.count(WHAT, WHO, THREE);
		assertThat(connected).hasValue(2);
	}

	/**
	 * When Valkey hangs, connecting takes long. Only the first request waits for it: the
	 * requests that waited for the lock meanwhile see the error and count on this server.
	 */
	@Test
	void onlyTheFirstRequestWaitsForAValkeyThatHangs() throws Exception {
		AtomicInteger connected = new AtomicInteger();
		RateLimiter hanging = new RateLimiter(() -> {
			connected.incrementAndGet();
			sleep(CONNECT_TIME);
			throw new RedisConnectionException("Unable to connect");
		});
		int requests = 10;
		CyclicBarrier together = new CyclicBarrier(requests);
		List<Future<Duration>> tookAll = new ArrayList<>();

		try (ExecutorService threads = Executors.newFixedThreadPool(requests)) {
			for (int i = 0; i < requests; i++) {
				String who = "203.0.113." + i;
				tookAll.add(threads.submit(() -> {
					together.await();
					long start = System.nanoTime();
					assertThat(hanging.count(WHAT, who, THREE)).isZero();
					return Duration.ofNanos(System.nanoTime() - start);
				}));
			}
			for (Future<Duration> took : tookAll) {
				// One after another, the last one would wait ten times as long
				assertThat(took.get()).isLessThan(CONNECT_TIME.multipliedBy(3));
			}
		}
		assertThat(connected).hasValue(1);
	}

	private static void sleep(Duration time) {
		try {
			Thread.sleep(time);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

	@SuppressWarnings("unchecked")
	private static ProxyManager<byte[]> closedConnection() {
		ProxyManager<byte[]> closed = mock(ProxyManager.class);
		given(closed.getProxy(any(), any())).willThrow(new RedisException("Connection is closed"));
		return closed;
	}

	private Set<String> counts() {
		return this.redis.keys("limits:v1:" + WHAT + "*");
	}

}
