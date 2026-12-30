package lk.agritech.connect.shared.limit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.stereotype.Component;

/**
 * Counts how often someone does something (ATC-002, ATC-100). The counts are in Valkey,
 * shared by all servers. When Valkey does not answer, this server counts by itself, so a
 * limit never disappears.
 */
@Component
public class RateLimiter {

	/** After a Valkey error it is left alone for this long, so requests stay fast. */
	static final Duration SKIP_AFTER_ERROR = Duration.ofSeconds(30);

	/** Most counts this server keeps by itself; the oldest go first. */
	static final int MAX_LOCAL = 10_000;

	private static final Duration VALKEY_TIMEOUT = Duration.ofSeconds(1);

	private static final String PREFIX = "limits:v1:";

	private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);

	/**
	 * The Valkey client in use now. Spring makes a new one when it restarts the
	 * connection.
	 */
	private final Supplier<Object> client;

	private final Function<Object, Connection> connect;

	/**
	 * Made at the first request, so the app also starts while Valkey is down.
	 * {@code null} again after an error: the next try makes a new one.
	 */
	private Connection valkey;

	/** The client that {@link #valkey} uses. */
	private Object connectedTo;

	/** {@link System#nanoTime()} of the last Valkey error, or {@code null}. */
	private volatile Long lastError;

	private final Map<String, Bucket> local = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
			return size() > MAX_LOCAL;
		}
	};

	@Autowired
	RateLimiter(LettuceConnectionFactory connections) {
		this(connections::getRequiredNativeClient, (client) -> connect((RedisClient) client));
	}

	/** Tests pass in a Valkey that does not answer. */
	public RateLimiter(Supplier<ProxyManager<byte[]>> connect) {
		this(() -> RateLimiter.class, (client) -> new Connection(connect.get(), () -> {
		}));
	}

	private RateLimiter(Supplier<Object> client, Function<Object, Connection> connect) {
		this.client = client;
		this.connect = connect;
	}

	private static Connection connect(RedisClient client) {
		StatefulRedisConnection<byte[], byte[]> connection = client.connect(ByteArrayCodec.INSTANCE);
		ProxyManager<byte[]> counts = Bucket4jLettuce.casBasedBuilder(connection)
			.expirationAfterWrite(
					ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(Duration.ofMinutes(1)))
			.requestTimeout(VALKEY_TIMEOUT)
			.build();
		return new Connection(counts, connection::closeAsync);
	}

	/**
	 * Counts one request.
	 * @param what the kind of request, for example {@code sign-in}
	 * @param who whose request it is, for example an address. Only its hash is kept
	 * @return how long to wait before the next try; {@link Duration#ZERO} when this
	 * request is fine
	 */
	public Duration count(String what, String who, Limit limit) {
		String key = key(what, who);
		BucketConfiguration configuration = configuration(limit);
		if (valkeyIsUsable()) {
			try {
				ProxyManager<byte[]> counts = valkey();
				if (counts != null) {
					ConsumptionProbe probe = counts.getProxy(bytes(key), () -> configuration)
						.tryConsumeAndReturnRemaining(1);
					this.lastError = null;
					return waitFor(probe);
				}
			}
			catch (RuntimeException ex) {
				valkeyFailed(ex);
			}
		}
		synchronized (this.local) {
			return waitFor(
					this.local.computeIfAbsent(key, (k) -> localBucket(configuration)).tryConsumeAndReturnRemaining(1));
		}
	}

	/** Starts the count again from zero. */
	public void forget(String what, String who) {
		String key = key(what, who);
		synchronized (this.local) {
			this.local.remove(key);
		}
		if (valkeyIsUsable()) {
			try {
				ProxyManager<byte[]> counts = valkey();
				if (counts != null) {
					counts.removeProxy(bytes(key));
				}
			}
			catch (RuntimeException ex) {
				valkeyFailed(ex);
			}
		}
	}

	/** Tests start without the counts and the last error of the test before. */
	void startAgain() {
		synchronized (this.local) {
			this.local.clear();
		}
		this.lastError = null;
	}

	private static Duration waitFor(ConsumptionProbe probe) {
		return probe.isConsumed() ? Duration.ZERO : Duration.ofNanos(Math.max(1, probe.getNanosToWaitForRefill()));
	}

	/**
	 * Connects again when Spring has replaced the client, for example after it stopped
	 * and started the Valkey connection. The old client is closed and would never answer.
	 * <p>
	 * When Valkey hangs, connecting takes seconds and the other requests wait for the
	 * lock. So a failed connection is noted before the lock is let go, and the requests
	 * that waited see it and count on this server: only the first one waits.
	 * @return {@code null} when Valkey failed while this request waited for the lock
	 */
	private synchronized ProxyManager<byte[]> valkey() {
		if (!valkeyIsUsable()) {
			return null;
		}
		Object now = this.client.get();
		if (this.valkey == null || now != this.connectedTo) {
			try {
				this.valkey = this.connect.apply(now);
			}
			catch (RuntimeException ex) {
				this.lastError = System.nanoTime();
				throw ex;
			}
			this.connectedTo = now;
		}
		return this.valkey.counts();
	}

	private synchronized void disconnect() {
		if (this.valkey != null) {
			this.valkey.close().run();
			this.valkey = null;
		}
	}

	private boolean valkeyIsUsable() {
		Long error = this.lastError;
		return error == null || System.nanoTime() - error >= SKIP_AFTER_ERROR.toNanos();
	}

	private void valkeyFailed(RuntimeException ex) {
		this.lastError = System.nanoTime();
		disconnect();
		log.warn("Valkey does not answer, requests are counted on this server for now: {}", ex.getMessage());
	}

	/** Hashed, so no email address or IP address is kept in Valkey. */
	private static String key(String what, String who) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(who.getBytes(StandardCharsets.UTF_8));
			return PREFIX + what + ":" + HexFormat.of().formatHex(hash);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("Every Java has SHA-256", ex);
		}
	}

	private static byte[] bytes(String key) {
		return key.getBytes(StandardCharsets.UTF_8);
	}

	private static BucketConfiguration configuration(Limit limit) {
		return BucketConfiguration.builder()
			.addLimit(
					Bandwidth.builder().capacity(limit.requests()).refillGreedy(limit.requests(), limit.per()).build())
			.build();
	}

	private static Bucket localBucket(BucketConfiguration limit) {
		return Bucket.builder().addLimit(limit.getBandwidths()[0]).build();
	}

	/** The counts in Valkey, and how to close the connection to them. */
	private record Connection(ProxyManager<byte[]> counts, Runnable close) {

	}

}
