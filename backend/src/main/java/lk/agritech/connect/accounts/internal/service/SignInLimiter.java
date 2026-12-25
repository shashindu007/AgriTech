package lk.agritech.connect.accounts.internal.service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.lettuce.core.RedisClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.stereotype.Component;

/**
 * Limits how often someone can try to sign in (ATC-002), so a password cannot be guessed
 * by trying many. Two limits count for every attempt:
 * <ul>
 * <li>the same account from the same place: 5 attempts, then one more every 3
 * minutes;</li>
 * <li>the same account from anywhere: 30 attempts, then one more every 2 minutes. It is
 * wider, so a stranger cannot easily lock the owner out, and it still holds when someone
 * pretends to be in many places.</li>
 * </ul>
 * The counts are in Valkey, shared by all servers. When Valkey does not answer, this
 * server counts by itself, so the limit never disappears.
 */
@Component
public class SignInLimiter {

	static final int PER_PLACE = 5;

	static final int PER_ACCOUNT = 30;

	/** After a Valkey error it is left alone for this long, so sign-in stays fast. */
	static final Duration SKIP_AFTER_ERROR = Duration.ofSeconds(30);

	/** Most counts this server keeps by itself; the oldest go first. */
	static final int MAX_LOCAL = 10_000;

	private static final Duration VALKEY_TIMEOUT = Duration.ofSeconds(1);

	private static final String PREFIX = "accounts:sign-in:v1:";

	private static final BucketConfiguration PLACE_LIMIT = limit(PER_PLACE, Duration.ofMinutes(15));

	private static final BucketConfiguration ACCOUNT_LIMIT = limit(PER_ACCOUNT, Duration.ofHours(1));

	private static final Logger log = LoggerFactory.getLogger(SignInLimiter.class);

	private final Supplier<ProxyManager<byte[]>> connect;

	/** Made at the first sign-in, so the app also starts while Valkey is down. */
	private ProxyManager<byte[]> valkey;

	/** {@link System#nanoTime()} of the last Valkey error, or {@code null}. */
	private volatile Long lastError;

	private final Map<String, Bucket> local = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
			return size() > MAX_LOCAL;
		}
	};

	@Autowired
	SignInLimiter(LettuceConnectionFactory connections) {
		this(() -> Bucket4jLettuce.casBasedBuilder((RedisClient) connections.getRequiredNativeClient())
			.expirationAfterWrite(
					ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(Duration.ofMinutes(1)))
			.requestTimeout(VALKEY_TIMEOUT)
			.build());
	}

	SignInLimiter(Supplier<ProxyManager<byte[]>> connect) {
		this.connect = connect;
	}

	/**
	 * Counts one attempt.
	 * @param email the normalized email address
	 * @param place where the request comes from, as far as we know
	 * @return {@code false} when there were too many attempts
	 */
	public boolean tryAttempt(String email, String place) {
		return consume(placeKey(email, place), PLACE_LIMIT) && consume(accountKey(email), ACCOUNT_LIMIT);
	}

	/** The right password was given: earlier typing mistakes no longer count. */
	public void reset(String email, String place) {
		forget(placeKey(email, place));
		forget(accountKey(email));
	}

	private boolean consume(String key, BucketConfiguration limit) {
		if (valkeyIsUsable()) {
			try {
				boolean allowed = valkey().getProxy(bytes(key), () -> limit).tryConsume(1);
				this.lastError = null;
				return allowed;
			}
			catch (RuntimeException ex) {
				valkeyFailed(ex);
			}
		}
		synchronized (this.local) {
			return this.local.computeIfAbsent(key, (k) -> localBucket(limit)).tryConsume(1);
		}
	}

	private void forget(String key) {
		synchronized (this.local) {
			this.local.remove(key);
		}
		if (valkeyIsUsable()) {
			try {
				valkey().removeProxy(bytes(key));
			}
			catch (RuntimeException ex) {
				valkeyFailed(ex);
			}
		}
	}

	private synchronized ProxyManager<byte[]> valkey() {
		if (this.valkey == null) {
			this.valkey = this.connect.get();
		}
		return this.valkey;
	}

	private boolean valkeyIsUsable() {
		Long error = this.lastError;
		return error == null || System.nanoTime() - error >= SKIP_AFTER_ERROR.toNanos();
	}

	private void valkeyFailed(RuntimeException ex) {
		this.lastError = System.nanoTime();
		log.warn("Valkey does not answer, sign-in attempts are counted on this server for now: {}", ex.getMessage());
	}

	/** Hashed, so no email address or IP address is kept in Valkey. */
	private static String placeKey(String email, String place) {
		return PREFIX + "place:" + RefreshToken.hash(email + "\n" + place);
	}

	private static String accountKey(String email) {
		return PREFIX + "account:" + RefreshToken.hash(email);
	}

	private static byte[] bytes(String key) {
		return key.getBytes(StandardCharsets.UTF_8);
	}

	private static BucketConfiguration limit(int attempts, Duration refill) {
		return BucketConfiguration.builder()
			.addLimit(Bandwidth.builder().capacity(attempts).refillGreedy(attempts, refill).build())
			.build();
	}

	private static Bucket localBucket(BucketConfiguration limit) {
		return Bucket.builder().addLimit(limit.getBandwidths()[0]).build();
	}

}
