package lk.agritech.connect.crops.internal.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.crops.internal.domain.ReminderType;
import lk.agritech.connect.crops.internal.repository.ReminderQueries;
import lk.agritech.connect.crops.internal.repository.ReminderQueries.DueReminder;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.notifications.SendResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatcher;

import org.springframework.transaction.PlatformTransactionManager;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

/** The job goes on after a problem, and tells JobRunr to try again (ATC-089). */
class DueReminderServiceTests {

	private static final Instant DUE = Instant.parse("2026-12-29T00:30:00Z");

	private final ReminderQueries reminders = mock();

	private final NotificationsApi notifications = mock();

	private final PlatformTransactionManager transactions = mock();

	private final DueReminderService service = new DueReminderService(this.reminders, this.notifications,
			this.transactions);

	@BeforeEach
	void threeAreDue() {
		given(this.reminders.listDue(any(), any(), anyLong(), anyInt())).willReturn(List.of(1L, 2L, 3L));
		given(this.reminders.lockDue(anyLong(), any(), any())).willAnswer(
				(call) -> Optional.of(new DueReminder(call.getArgument(0), 7, ReminderType.WATERING, null, DUE, null)));
		given(this.notifications.send(any())).willReturn(SendResult.SENT);
	}

	@Test
	void oneThatFailsDoesNotStopTheOthers() {
		given(this.notifications.send(argThat(isAbout(2)))).willThrow(new IllegalArgumentException("Broken"));

		assertThatIllegalStateException().isThrownBy(this.service::sendDue)
			.withMessage("1 of the due reminders could not be sent")
			.withCauseInstanceOf(IllegalArgumentException.class);

		then(this.reminders).should().saveDelivery(eq(1L), argThat((delivery) -> delivery.dueAt().equals(DUE)));
		then(this.reminders).should(never()).saveDelivery(eq(2L), any());
		then(this.reminders).should().saveDelivery(eq(3L), any());
		// What was half done for the second one is undone
		then(this.transactions).should().rollback(any());
	}

	@Test
	void workTheFarmerFinishedAMomentAgoIsLeftOut() {
		given(this.reminders.lockDue(eq(2L), any(), any())).willReturn(Optional.empty());

		this.service.sendDue();

		then(this.notifications).should(never()).send(argThat(isAbout(2)));
		then(this.reminders).should(never()).saveDelivery(eq(2L), any());
	}

	@Test
	void oneThatWasSentBeforeCountsAsSent() {
		given(this.notifications.send(argThat(isAbout(1)))).willReturn(SendResult.ALREADY_SENT);
		given(this.notifications.send(argThat(isAbout(3)))).willReturn(SendResult.SWITCHED_OFF);

		this.service.sendDue();

		then(this.reminders).should().saveDelivery(eq(1L), argThat((delivery) -> delivery.sent()));
		then(this.reminders).should().saveDelivery(eq(3L), argThat((delivery) -> !delivery.sent()));
	}

	private static ArgumentMatcher<NewNotification> isAbout(long reminderId) {
		return (notification) -> notification != null && notification.link().endsWith("=" + reminderId);
	}

}
