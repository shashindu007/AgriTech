package lk.agritech.connect.accounts.internal.service;

import java.util.concurrent.atomic.AtomicInteger;

import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.lettuce.core.RedisConnectionException;
import lk.agritech.connect.shared.limit.RateLimiter;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sign-in attempts stay limited when Valkey is down (ATC-002). The normal case runs with
 * a real Valkey in {@code SignInApiTests}.
 */
class SignInLimiterTests {

	private static final String EMAIL = "test.farmer@example.com";

	private static final String PLACE = "203.0.113.7";

	private final AtomicInteger connections = new AtomicInteger();

	private final SignInLimiter limiter = new SignInLimiter(new RateLimiter(this::valkeyIsDown));

	@Test
	void countsOnThisServerAndAsksValkeyOnlyOnce() {
		for (int i = 0; i < SignInLimiter.PER_PLACE; i++) {
			assertThat(this.limiter.tryAttempt(EMAIL, PLACE)).isTrue();
		}

		assertThat(this.limiter.tryAttempt(EMAIL, PLACE)).isFalse();
		assertThat(this.limiter.tryAttempt("other@example.com", PLACE)).isTrue();
		assertThat(this.connections).hasValue(1);
	}

	@Test
	void limitsTheAccountFromManyPlaces() {
		for (int i = 0; i < SignInLimiter.PER_ACCOUNT; i++) {
			assertThat(this.limiter.tryAttempt(EMAIL, "203.0.113." + i)).isTrue();
		}

		assertThat(this.limiter.tryAttempt(EMAIL, "203.0.113.99")).isFalse();
	}

	@Test
	void aRightPasswordStartsAgain() {
		for (int i = 0; i < SignInLimiter.PER_PLACE; i++) {
			this.limiter.tryAttempt(EMAIL, PLACE);
		}

		this.limiter.reset(EMAIL, PLACE);

		assertThat(this.limiter.tryAttempt(EMAIL, PLACE)).isTrue();
	}

	private ProxyManager<byte[]> valkeyIsDown() {
		this.connections.incrementAndGet();
		throw new RedisConnectionException("down");
	}

}
