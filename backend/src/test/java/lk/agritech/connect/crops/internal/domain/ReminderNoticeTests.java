package lk.agritech.connect.crops.internal.domain;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What a farmer reads about the notification of a reminder (ATC-089). */
class ReminderNoticeTests {

	private static final Instant NOW = Instant.parse("2026-12-29T05:00:00Z");

	private static final Instant LATER = NOW.plus(Duration.ofHours(1));

	private static final Instant BEFORE = NOW.minus(Duration.ofHours(1));

	@Test
	void openWorkInTheFutureIsPlannedOnlyWhenTheFarmerWantsIt() {
		assertThat(ReminderNotice.of(LATER, true, null, true, NOW)).contains(ReminderNotice.PLANNED);
		assertThat(ReminderNotice.of(LATER, true, null, false, NOW)).contains(ReminderNotice.SWITCHED_OFF);
	}

	@Test
	void whatTheJobDidDoesNotChangeWithTheSettings() {
		ReminderDelivery sent = new ReminderDelivery(BEFORE, NOW, true);
		ReminderDelivery notSent = new ReminderDelivery(BEFORE, NOW, false);

		assertThat(ReminderNotice.of(BEFORE, true, sent, false, NOW)).contains(ReminderNotice.SENT);
		assertThat(ReminderNotice.of(BEFORE, false, sent, true, NOW)).contains(ReminderNotice.SENT);
		assertThat(ReminderNotice.of(BEFORE, true, notSent, true, NOW)).contains(ReminderNotice.NOT_SENT);
	}

	@Test
	void movedWorkIsPlannedAgain() {
		ReminderDelivery sent = new ReminderDelivery(BEFORE, NOW, true);

		assertThat(ReminderNotice.of(LATER, true, sent, true, NOW)).contains(ReminderNotice.PLANNED);
	}

	@Test
	void nothingIsSaidWhenWeDoNotKnow() {
		// The job has not run yet, or it is a row from before ATC-089
		assertThat(ReminderNotice.of(BEFORE, true, null, true, NOW)).isEmpty();
		assertThat(ReminderNotice.of(LATER, false, null, true, NOW)).isEmpty();
	}

}
