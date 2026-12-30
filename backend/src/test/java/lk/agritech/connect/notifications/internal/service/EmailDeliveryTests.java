package lk.agritech.connect.notifications.internal.service;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.internal.domain.DeliveryChannel;
import lk.agritech.connect.notifications.internal.domain.DeliveryRules;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries;
import lk.agritech.connect.shared.mail.Email;
import lk.agritech.connect.shared.mail.EmailNotSentException;
import lk.agritech.connect.shared.mail.EmailSender;
import lk.agritech.connect.shared.mail.MailProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * From a notification to an email that left the app (ATC-087): who gets one, what happens
 * when the email server has a problem, and the link that stops it. The email server is a
 * list in this test, and the clock can be moved. Made-up people only.
 */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class EmailDeliveryTests {

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private NotificationService notifications;

	@Autowired
	private DeliveryQueries deliveries;

	@Autowired
	private PreferenceService preferences;

	@Autowired
	private UnsubscribeService unsubscribe;

	@Autowired
	private AccountsApi accounts;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private final TestServer server = new TestServer();

	private FarmsTestData farms;

	private long me;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.me = this.farms.farmer();
		this.jdbc.update("update users set preferred_language = 'EN' where id = ?", this.me);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from notifications");
		this.jdbc.update("delete from notification_preferences");
		this.jdbc.update("delete from email_unsubscribe_codes");
		this.farms.deleteAll();
	}

	@Test
	void nobodyGetsAnEmailWithoutAskingForIt() {
		news("offer:1");

		assertThat(statuses()).isEmpty();
	}

	@Test
	void sendsOneEmailForEachNotification() {
		wantEmail(true, true);
		news("offer:1");
		news("offer:1");
		runAfter(Duration.ZERO);
		runAfter(Duration.ofMinutes(1));

		assertThat(this.server.emails).singleElement().satisfies((email) -> {
			assertThat(email.subject()).isEqualTo("Your offer was accepted");
			assertThat(email.text()).contains("http://localhost:5173/market/orders/5");
		});
		assertThat(statuses()).containsExactly("SENT");
	}

	@Test
	void aTypeThatIsOffInTheAppSendsNoEmail() {
		wantEmail(false, true);
		news("offer:1");

		assertThat(statuses()).isEmpty();
	}

	@Test
	void newsThatIsAlwaysOnInTheAppCanAlsoComeByEmail() {
		this.jdbc.update("""
				insert into notification_preferences (user_id, type, in_app_enabled, email_enabled)
				values (?, 'MODERATION', true, true)
				""", this.me);
		send(new NewNotification(this.me, NotificationType.MODERATION, Map.of("result", "WARNED"), "/market", "m:1"));
		runAfter(Duration.ZERO);

		assertThat(this.server.emails).hasSize(1);
	}

	@Test
	void aChangeThatIsUndoneSendsNothing() {
		wantEmail(true, true);
		new TransactionTemplate(this.transactionManager).executeWithoutResult((status) -> {
			this.notifications.send(offerAccepted("offer:1"));
			status.setRollbackOnly();
		});

		assertThat(statuses()).isEmpty();
	}

	@Test
	void triesAgainLaterAndThenItIsSent(CapturedOutput output) {
		wantEmail(true, true);
		news("offer:1");
		this.server.broken = true;
		runAfter(Duration.ZERO);

		assertThat(statuses()).containsExactly("WAITING");
		assertThat(this.jdbc.queryForObject("select last_error from notification_deliveries", String.class))
			.isEqualTo("TestProblem");
		// Not yet: it waits a minute
		this.server.broken = false;
		runAfter(Duration.ofSeconds(30));
		assertThat(this.server.emails).isEmpty();

		runAfter(Duration.ofSeconds(90));
		assertThat(this.server.emails).hasSize(1);
		assertThat(statuses()).containsExactly("SENT");
		assertThat(output).doesNotContain("@example.com").doesNotContain("Test Farmer");
	}

	@Test
	void stopsAfterFiveTries() {
		wantEmail(true, true);
		news("offer:1");
		this.server.broken = true;
		for (int hour = 0; hour < 8; hour++) {
			runAfter(Duration.ofHours(hour * 3L));
		}

		assertThat(this.server.tries).isEqualTo(5);
		assertThat(statuses()).containsExactly("FAILED");
	}

	@Test
	void stopsTheRunWhenTheServerHasAProblem() {
		wantEmail(true, true);
		for (int i = 0; i < 6; i++) {
			news("offer:" + i);
		}
		this.server.broken = true;
		runAfter(Duration.ZERO);

		assertThat(this.server.tries).isEqualTo(3);
	}

	/**
	 * The app stopped after taking the row: another run sends it when the time is over.
	 */
	@Test
	void anEmailThatWasTakenButNotMarkedIsSentLater() {
		wantEmail(true, true);
		news("offer:1");
		Instant now = Instant.now();
		assertThat(this.deliveries.claim(DeliveryChannel.EMAIL, now, now.plus(Duration.ofMinutes(10)))).isPresent();

		runAfter(Duration.ofMinutes(1));
		assertThat(this.server.emails).isEmpty();
		runAfter(Duration.ofMinutes(11));
		assertThat(this.server.emails).hasSize(1);
	}

	@Test
	void skipsWhatIsNotWantedAnyMoreOrTooOld() {
		wantEmail(true, true);
		news("offer:1");
		wantEmail(true, false);
		runAfter(Duration.ZERO);
		assertThat(statuses()).containsExactly("SKIPPED");

		wantEmail(true, true);
		news("offer:2");
		runAfter(Duration.ofHours(25));
		assertThat(statuses()).containsExactly("SKIPPED", "SKIPPED");
		assertThat(this.server.emails).isEmpty();
	}

	@Test
	void aSuspendedAccountGetsNoEmail() {
		wantEmail(true, true);
		news("offer:1");
		this.jdbc.update("update users set status = 'SUSPENDED' where id = ?", this.me);
		runAfter(Duration.ZERO);

		assertThat(statuses()).containsExactly("SKIPPED");
		assertThat(this.server.emails).isEmpty();
	}

	@Test
	void theLinkInEveryEmailStopsAllEmailsButNotTheApp() {
		wantEmail(true, true);
		news("offer:1");
		news("offer:2");
		runAfter(Duration.ZERO);
		List<String> links = this.server.emails.stream().map(Email::unsubscribeUrl).distinct().toList();
		assertThat(links).singleElement().asString().startsWith("http://localhost:5173/api/notifications/unsubscribe");

		this.unsubscribe.stopEmails(links.getFirst().split("code=")[1]);
		news("offer:3");
		runAfter(Duration.ZERO);

		assertThat(this.server.emails).hasSize(2);
		assertThat(this.notifications.unreadCount(this.me).unread()).isEqualTo(3);
	}

	@Test
	void sendsOnlySomeEmailsToOneUserEachDay() {
		wantEmail(true, true);
		for (int i = 0; i < DeliveryRules.MOST_PER_DAY + 2; i++) {
			news("offer:" + i);
		}
		runAfter(Duration.ZERO);

		assertThat(this.server.emails).hasSize(DeliveryRules.MOST_PER_DAY);
		assertThat(this.jdbc.queryForList("select last_error from notification_deliveries where status = 'SKIPPED'",
				String.class))
			.containsExactly("DailyLimit", "DailyLimit");
		// All of it is in the app
		assertThat(this.notifications.unreadCount(this.me).unread()).isEqualTo(DeliveryRules.MOST_PER_DAY + 2);

		// Someone else still gets theirs
		long first = this.me;
		this.me = this.farms.farmer();
		wantEmail(true, true);
		news("offer:1");
		runAfter(Duration.ZERO);
		assertThat(this.server.emails).hasSize(DeliveryRules.MOST_PER_DAY + 1);

		// A day later there is room again
		this.me = first;
		this.jdbc.update("update notification_deliveries set last_attempt_at = last_attempt_at - interval '25 hours'");
		news("offer:next-day");
		runAfter(Duration.ZERO);
		assertThat(this.server.emails).hasSize(DeliveryRules.MOST_PER_DAY + 2);
	}

	private void wantEmail(boolean inApp, boolean email) {
		this.jdbc.update("""
				insert into notification_preferences (user_id, type, in_app_enabled, email_enabled)
				values (?, 'OFFER_UPDATE', ?, ?)
				on conflict (user_id, type) do update
				set in_app_enabled = excluded.in_app_enabled, email_enabled = excluded.email_enabled
				""", this.me, inApp, email);
	}

	private void news(String eventKey) {
		send(offerAccepted(eventKey));
	}

	private NewNotification offerAccepted(String eventKey) {
		return new NewNotification(this.me, NotificationType.OFFER_UPDATE, Map.of("result", "ACCEPTED"),
				"/market/orders/5", eventKey);
	}

	private void send(NewNotification notification) {
		new TransactionTemplate(this.transactionManager)
			.executeWithoutResult((status) -> this.notifications.send(notification));
	}

	/** Runs the job as if this much time had passed. */
	private void runAfter(Duration time) {
		Clock clock = Clock.fixed(Instant.now().plus(time), ZoneOffset.UTC);
		new EmailDeliveryService(new DeliveryRunner(this.deliveries, this.preferences, clock), this.deliveries,
				this.unsubscribe, this.accounts, this.server,
				new MailProperties("", 587, "", "", true, "", URI.create("http://localhost:5173")))
			.sendDue();
	}

	private List<String> statuses() {
		return this.jdbc.queryForList("select status from notification_deliveries order by id", String.class);
	}

	/** Keeps what it gets, or refuses everything. */
	private static final class TestServer implements EmailSender {

		private final List<Email> emails = new ArrayList<>();

		private int tries;

		private boolean broken;

		@Override
		public void send(Email email) {
			throw new UnsupportedOperationException();
		}

		@Override
		public void sendAndWait(Email email) {
			this.tries++;
			if (this.broken) {
				throw new EmailNotSentException("TestProblem");
			}
			this.emails.add(email);
		}

	}

}
