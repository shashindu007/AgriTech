package lk.agritech.connect.notifications;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.accounts.events.VerificationDecided;
import lk.agritech.connect.accounts.events.VerificationRemoved;
import lk.agritech.connect.crops.internal.job.DueReminderJob;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.jobrunr.storage.StorageProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.awaitility.Awaitility.await;

/** The notification centre and what fills it (ATC-085). Made-up people only. */
@IntegrationTest
@AutoConfigureMockMvc
class NotificationsApiTests {

	private static final String PATH = "/api/notifications/notifications";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private NotificationsApi notifications;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private ApplicationEventPublisher events;

	@Autowired
	private DueReminderJob job;

	@Autowired
	private StorageProvider jobs;

	private FarmsTestData farms;

	private long me;

	private long someoneElse;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.me = this.farms.farmer();
		this.someoneElse = this.farms.farmer();
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from farm_reminders");
		this.jdbc.update("delete from notifications");
		this.farms.deleteAll();
	}

	@Test
	void theNewestComeFirstWithAnUnreadCount() {
		send(this.me, "one");
		send(this.me, "two");
		send(this.someoneElse, "three");

		MvcTestResult list = get("");
		assertThat(list).hasStatusOk();
		assertThat(list).bodyJson().extractingPath("$.items[*].params.name").asArray().containsExactly("two", "one");
		assertThat(list).bodyJson().extractingPath("$.items[0].type").isEqualTo("OFFER_UPDATE");
		assertThat(list).bodyJson().extractingPath("$.items[0].link").isEqualTo("/market");
		assertThat(list).bodyJson().extractingPath("$.items[0].read").isEqualTo(false);
		assertThat(unread(get("/unread-count"))).isEqualTo(2);
	}

	@Test
	void theListHasPages() {
		List.of("one", "two", "three").forEach((name) -> send(this.me, name));

		MvcTestResult second = get("?page=1&size=2");

		assertThat(second).bodyJson().extractingPath("$.items[*].params.name").asArray().containsExactly("one");
		assertThat(second).bodyJson().extractingPath("$.totalItems").isEqualTo(3);
		assertThat(second).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
	}

	@ParameterizedTest
	@ValueSource(strings = { "?page=-1", "?size=0", "?size=101" })
	void aPageThatDoesNotExistIs400(String query) {
		assertThat(get(query)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void openingOneMarksOnlyThatOneAsRead() {
		send(this.me, "one");
		send(this.me, "two");
		long newest = newestId();

		assertThat(unread(post("/" + newest + "/read"))).isEqualTo(1);
		assertThat(unread(post("/" + newest + "/read"))).isEqualTo(1);

		assertThat(get("")).bodyJson().extractingPath("$.items[*].read").asArray().containsExactly(true, false);
	}

	@Test
	void someoneElsesNotificationIs404() {
		send(this.someoneElse, "one");

		assertThat(post("/" + newestId() + "/read")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.jdbc.queryForObject("select count(*) from notifications where read_at is null", Integer.class))
			.isOne();
	}

	@Test
	void markingAllKeepsTheOnesTheUserDidNotSeeYet() {
		send(this.me, "one");
		send(this.me, "two");
		send(this.someoneElse, "one");
		long seen = newestId() - 1;
		send(this.me, "just now");

		assertThat(unread(post("/read-all?upToId=" + seen))).isEqualTo(1);
		assertThat(this.jdbc.queryForObject("select count(*) from notifications where read_at is null", Integer.class))
			.isEqualTo(2);
	}

	@Test
	void theSameEventIsToldOnce() {
		send(this.me, "one");
		send(this.me, "one");

		assertThat(unread(get("/unread-count"))).isEqualTo(1);
	}

	@Test
	void aNotificationBelongsToTheChangeOfTheCaller() {
		assertThatExceptionOfType(IllegalTransactionStateException.class)
			.isThrownBy(() -> this.notifications.send(notification(this.me, "one")));

		new TransactionTemplate(this.transactionManager).executeWithoutResult((status) -> {
			this.notifications.send(notification(this.me, "one"));
			status.setRollbackOnly();
		});
		assertThat(unread(get("/unread-count"))).isZero();
	}

	@Test
	void aLinkToAnotherWebsiteIsRefused() {
		assertThatIllegalArgumentException().isThrownBy(
				() -> new NewNotification(1, NotificationType.PRICE_ALERT, Map.of(), "//example.com", "price:1"));
		assertThatIllegalArgumentException().isThrownBy(
				() -> new NewNotification(1, NotificationType.PRICE_ALERT, Map.of(), "https://example.com", "price:1"));
	}

	@Test
	void theResultOfAVerificationArrivesWithTheReason() {
		new TransactionTemplate(this.transactionManager).executeWithoutResult((status) -> {
			this.events.publishEvent(new VerificationDecided(5, this.me, "DEALER", false, "Number not found"));
			this.events.publishEvent(new VerificationDecided(6, this.someoneElse, "FARMER", true, null));
		});

		await().atMost(Duration.ofSeconds(10))
			.untilAsserted(
					() -> assertThat(this.jdbc.queryForObject("select count(*) from notifications", Integer.class))
						.isEqualTo(2));
		MvcTestResult list = get("");
		assertThat(list).bodyJson().extractingPath("$.items[0].type").isEqualTo("VERIFICATION_RESULT");
		assertThat(list).bodyJson().extractingPath("$.items[0].params.result").isEqualTo("REJECTED");
		assertThat(list).bodyJson().extractingPath("$.items[0].params.reason").isEqualTo("Number not found");
		assertThat(list).bodyJson().extractingPath("$.items[0].link").isEqualTo("/application");
		assertThat(this.jdbc.queryForObject("select link from notifications where user_id = ?", String.class,
				this.someoneElse))
			.isEqualTo("/profile");
	}

	@Test
	void aRemovedVerificationIsToldWithTheReasonAlsoAfterTheApproval() {
		// The same request was approved before, so both messages must arrive
		new TransactionTemplate(this.transactionManager).executeWithoutResult(
				(status) -> this.events.publishEvent(new VerificationDecided(7, this.me, "DEALER", true, null)));
		await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(unread(get("/unread-count"))).isOne());

		new TransactionTemplate(this.transactionManager).executeWithoutResult((status) -> this.events
			.publishEvent(new VerificationRemoved(7, this.me, "DEALER", "Details are not true")));

		await().atMost(Duration.ofSeconds(10))
			.untilAsserted(() -> assertThat(unread(get("/unread-count"))).isEqualTo(2));
		MvcTestResult list = get("");
		assertThat(list).bodyJson().extractingPath("$.items[0].params.result").isEqualTo("REMOVED");
		assertThat(list).bodyJson().extractingPath("$.items[0].params.reason").isEqualTo("Details are not true");
		assertThat(list).bodyJson().extractingPath("$.items[0].link").isEqualTo("/application");
	}

	@Test
	void dueWorkIsAnnouncedOnceForEachTime() {
		long due = reminder("Weeding", Instant.now().minus(Duration.ofMinutes(5)), "OPEN");
		reminder("Later", Instant.now().plus(Duration.ofHours(1)), "OPEN");
		reminder("Finished", Instant.now().minus(Duration.ofMinutes(5)), "DONE");
		reminder("Too old", Instant.now().minus(Duration.ofDays(2)), "OPEN");

		this.job.run();
		this.job.run();

		MvcTestResult list = get("");
		assertThat(list).bodyJson().extractingPath("$.items[*].params.title").asArray().containsExactly("Weeding");
		assertThat(list).bodyJson().extractingPath("$.items[0].type").isEqualTo("CROP_REMINDER");
		assertThat(list).bodyJson().extractingPath("$.items[0].params.work").isEqualTo("OTHER");
		assertThat(list).bodyJson().extractingPath("$.items[0].link").isEqualTo("/farm/reminders?reminder=" + due);

		// The farmer moved the work; the new time has come too
		this.jdbc.update("update farm_reminders set due_at = now() - interval '1 minute' where id = ?", due);
		this.job.run();
		assertThat(unread(get("/unread-count"))).isEqualTo(2);
	}

	@Test
	void theJobIsPlanned() {
		assertThat(this.jobs.getRecurringJobs()).extracting((planned) -> planned.getId())
			.containsOnlyOnce(DueReminderJob.ID);
	}

	private long reminder(String title, Instant dueAt, String status) {
		return this.jdbc.queryForObject("""
				insert into farm_reminders (farmer_id, reminder_type, title, due_at, status)
				values (?, 'OTHER', ?, ?, ?) returning id
				""", Long.class, this.me, title, Timestamp.from(dueAt), status);
	}

	private void send(long userId, String name) {
		new TransactionTemplate(this.transactionManager)
			.executeWithoutResult((status) -> this.notifications.send(notification(userId, name)));
	}

	private static NewNotification notification(long userId, String name) {
		return new NewNotification(userId, NotificationType.OFFER_UPDATE, Map.of("name", name), "/market",
				"offer:" + name);
	}

	private long newestId() {
		return this.jdbc.queryForObject("select max(id) from notifications", Long.class);
	}

	private MvcTestResult get(String path) {
		return exchange(HttpMethod.GET, path);
	}

	private MvcTestResult post(String path) {
		return exchange(HttpMethod.POST, path);
	}

	private MvcTestResult exchange(HttpMethod method, String path) {
		return this.mvc.method(method)
			.uri(PATH + path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(this.me, Set.of("FARMER")).value())
			.exchange();
	}

	private static int unread(MvcTestResult result) {
		assertThat(result).hasStatusOk();
		return JsonPath.read(new String(result.getResponse().getContentAsByteArray()), "$.unread");
	}

}
