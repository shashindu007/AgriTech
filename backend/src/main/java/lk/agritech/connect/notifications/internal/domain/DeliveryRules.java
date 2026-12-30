package lk.agritech.connect.notifications.internal.domain;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * When an email (ATC-087) or a push message (ATC-088) that did not go out is tried again.
 */
public final class DeliveryRules {

	/** News that is older than this helps nobody, for example after a long break. */
	public static final Duration MOST_AGE = Duration.ofDays(1);

	/**
	 * Most emails for one user in 24 hours. Nobody checks an address at registration, so
	 * this also protects a stranger. The news itself is always in the app.
	 */
	public static final int MOST_PER_DAY = 10;

	/** Saved as the problem of an email above {@link #MOST_PER_DAY}. */
	public static final String TOO_MANY = "DailyLimit";

	/**
	 * A short problem is over in minutes, a long one in hours. After the last wait we
	 * stop.
	 */
	private static final List<Duration> WAITS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
			Duration.ofMinutes(30), Duration.ofHours(2));

	private DeliveryRules() {
	}

	/**
	 * @param attempts how often it was tried, the last one included
	 * @return how long to wait, or empty when it was tried often enough
	 */
	public static Optional<Duration> waitAfter(int attempts) {
		return (attempts <= WAITS.size()) ? Optional.of(WAITS.get(attempts - 1)) : Optional.empty();
	}

}
