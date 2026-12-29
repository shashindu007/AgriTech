package lk.agritech.connect.notifications.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.BiFunction;

import lk.agritech.connect.notifications.internal.domain.DeliveryChannel;
import lk.agritech.connect.notifications.internal.domain.DeliveryRules;
import lk.agritech.connect.notifications.internal.domain.DeliveryStatus;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries.DueDelivery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Sends what waits in one channel: emails (ATC-087) or push messages (ATC-088). Each one
 * is taken, sent and marked in three steps, without a transaction around the other
 * server: a slow server never holds a database connection. When the app stops between
 * sending and marking, it goes out twice; it is never lost.
 */
@Component
class DeliveryRunner {

	/** One run never takes longer than a few minutes, also with a slow server. */
	private static final int MOST_PER_RUN = 100;

	/** After some failures in a row the server has a problem, not the messages. */
	private static final int MOST_FAILURES_IN_A_ROW = 3;

	/** Far longer than one message can take, so nobody else sends it meanwhile. */
	private static final Duration LEASE = Duration.ofMinutes(10);

	private static final Logger log = LoggerFactory.getLogger(DeliveryRunner.class);

	private final DeliveryQueries deliveries;

	private final PreferenceService preferences;

	private final Clock clock;

	@Autowired
	DeliveryRunner(DeliveryQueries deliveries, PreferenceService preferences) {
		this(deliveries, preferences, Clock.systemUTC());
	}

	DeliveryRunner(DeliveryQueries deliveries, PreferenceService preferences, Clock clock) {
		this.deliveries = deliveries;
		this.preferences = preferences;
		this.clock = clock;
	}

	/**
	 * Sends what is due now. What fails is tried again by a later run.
	 * @param sender sends one of them; it gets the moment of this try
	 */
	void sendDue(DeliveryChannel channel, BiFunction<DueDelivery, Instant, DeliveryOutcome> sender) {
		int failures = 0;
		for (int i = 0; i < MOST_PER_RUN && failures < MOST_FAILURES_IN_A_ROW; i++) {
			Instant now = this.clock.instant();
			DueDelivery due = this.deliveries.claim(channel, now, now.plus(LEASE)).orElse(null);
			if (due == null) {
				return;
			}
			DeliveryOutcome outcome = isStillWanted(channel, due, now) ? sender.apply(due, now)
					: DeliveryOutcome.SKIPPED;
			if (outcome.hasFailed()) {
				failures++;
				failed(channel, due, outcome.problem());
			}
			else {
				failures = 0;
				this.deliveries.finish(due.id(), outcome.status(), outcome.problem());
			}
		}
	}

	/** The user may have changed their mind since the news was saved. */
	private boolean isStillWanted(DeliveryChannel channel, DueDelivery due, Instant now) {
		return due.createdAt().plus(DeliveryRules.MOST_AGE).isAfter(now)
				&& this.preferences.choice(due.userId(), due.type()).on(channel);
	}

	private void failed(DeliveryChannel channel, DueDelivery due, String problem) {
		Optional<Duration> wait = DeliveryRules.waitAfter(due.attempts());
		if (wait.isPresent()) {
			this.deliveries.tryAgain(due.id(), this.clock.instant().plus(wait.get()), problem);
			log.info("{} {} was not sent ({}), attempt {}; it is tried again in {}", channel, due.id(), problem,
					due.attempts(), wait.get());
		}
		else {
			this.deliveries.finish(due.id(), DeliveryStatus.FAILED, problem);
			log.warn("{} {} was not sent ({}) after {} attempts; we stop", channel, due.id(), problem, due.attempts());
		}
	}

}
