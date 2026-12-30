package lk.agritech.connect.shared.limit;

import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Clears the request counts between tests (ATC-100): those in Valkey and those the server
 * keeps by itself while Valkey does not answer.
 */
public final class LimitCounts {

	private LimitCounts() {
	}

	/**
	 * @param what the start of the kind of request, for example {@code sign-in}
	 */
	public static void clear(RateLimiter limiter, StringRedisTemplate redis, String what) {
		limiter.startAgain();
		redis.delete(redis.keys("limits:v1:" + what + "*"));
	}

}
