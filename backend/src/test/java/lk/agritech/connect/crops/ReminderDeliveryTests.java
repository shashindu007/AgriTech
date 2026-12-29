package lk.agritech.connect.crops;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.crops.internal.job.DueReminderJob;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** Reminders are sent when they are due, once, and the farmer sees it (ATC-089). */
@IntegrationTest
@AutoConfigureMockMvc
class ReminderDeliveryTests {

	private static final Duration DUE = Duration.ofMinutes(-5);

	private static final Duration LATER = Duration.ofHours(3);

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private DueReminderJob job;

	private FarmsTestData farms;

	private long me;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.me = this.farms.farmer();
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from farm_reminders");
		this.jdbc.update("delete from notifications");
		this.jdbc.update("delete from notification_preferences");
		this.farms.deleteAll();
	}

	@Test
	void theFarmerSeesWhatIsPlannedAndWhatWasSent() {
		reminder("Weeding", DUE);
		reminder("Buy seeds", LATER);

		this.job.run();

		assertThat(notices()).containsExactly("SENT", "PLANNED");
		assertThat(open()).bodyJson().extractingPath("$[0].notice.sentAt").asString().isNotBlank();
		assertThat(open()).bodyJson().extractingPath("$[1].notice.sentAt").isNull();
	}

	@Test
	void switchedOffRemindersAreNotSentLaterEither() {
		reminder("Weeding", DUE);
		reminder("Buy seeds", LATER);
		wantReminders(false);

		this.job.run();
		assertThat(notices()).containsExactly("NOT_SENT", "SWITCHED_OFF");

		// Switched on again: old work is not announced now, new work is
		wantReminders(true);
		this.job.run();
		assertThat(sentTitles()).isEmpty();
		assertThat(notices()).containsExactly("NOT_SENT", "PLANNED");
	}

	@Test
	void movedWorkIsAnnouncedAgainAtItsNewTime() {
		long id = reminder("Weeding", DUE);
		this.job.run();

		move(id, LATER);
		this.job.run();
		assertThat(notices()).containsExactly("PLANNED");
		assertThat(sentTitles()).hasSize(1);

		move(id, Duration.ofMinutes(-1));
		this.job.run();
		assertThat(notices()).containsExactly("SENT");
		assertThat(sentTitles()).hasSize(2);
	}

	@Test
	void twoRunsAtTheSameMomentSendEachReminderOnce() {
		Stream.of("one", "two", "three", "four", "five").forEach((title) -> reminder(title, DUE));

		CompletableFuture.allOf(CompletableFuture.runAsync(this.job::run), CompletableFuture.runAsync(this.job::run))
			.join();

		assertThat(sentTitles()).containsExactlyInAnyOrder("one", "two", "three", "four", "five");
	}

	private long reminder(String title, Duration fromNow) {
		return this.jdbc.queryForObject(
				"""
						insert into farm_reminders (farmer_id, reminder_type, title, due_at) values (?, 'OTHER', ?, ?) returning id
						""",
				Long.class, this.me, title, Timestamp.from(Instant.now().plus(fromNow)));
	}

	private void move(long id, Duration fromNow) {
		this.jdbc.update("update farm_reminders set due_at = ? where id = ?",
				Timestamp.from(Instant.now().plus(fromNow)), id);
	}

	private void wantReminders(boolean wanted) {
		assertThat(this.mvc.put()
			.uri("/api/notifications/preferences")
			.header(HttpHeaders.AUTHORIZATION, token())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"choices\": [{\"type\": \"CROP_REMINDER\", \"inApp\": " + wanted + "}]}")).hasStatusOk();
	}

	private List<String> sentTitles() {
		return this.jdbc.queryForList("select params ->> 'title' from notifications where user_id = ? order by id",
				String.class, this.me);
	}

	private List<String> notices() {
		MvcTestResult result = open();
		assertThat(result).hasStatusOk();
		return JsonPath.read(new String(result.getResponse().getContentAsByteArray()), "$[*].notice.state");
	}

	private MvcTestResult open() {
		return this.mvc.get()
			.uri("/api/crops/reminders?status=OPEN")
			.header(HttpHeaders.AUTHORIZATION, token())
			.exchange();
	}

	private String token() {
		return "Bearer " + this.issuer.issue(this.me, Set.of("FARMER")).value();
	}

}
