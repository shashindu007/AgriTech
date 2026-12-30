package lk.agritech.connect.notifications.internal.service;

import java.io.IOException;
import java.net.URI;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.TestPushKeys;
import lk.agritech.connect.notifications.internal.domain.DeliveryRules;
import lk.agritech.connect.notifications.internal.repository.DeliveryQueries;
import lk.agritech.connect.notifications.internal.repository.PushSubscriptionQueries;
import lk.agritech.connect.shared.mail.Email;
import lk.agritech.connect.shared.mail.EmailSender;
import lk.agritech.connect.shared.mail.MailProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * From a notification to the browsers of a user (ATC-088). The push services of Google
 * and Mozilla are a map in this test, and the clock can be moved. Made-up people only.
 */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class PushDeliveryTests {

	private static final TestPushKeys KEYS = TestPushKeys.make();

	private static final String PHONE = "https://fcm.googleapis.com/fcm/send/test%2Fphone:1";

	private static final String LAPTOP = "https://updates.push.services.mozilla.com/wpush/v2/test-laptop";

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private NotificationService notifications;

	@Autowired
	private DeliveryQueries deliveries;

	@Autowired
	private PreferenceService preferences;

	@Autowired
	private PushSubscriptionQueries subscriptions;

	@Autowired
	private AccountsApi accounts;

	@Autowired
	private JsonMapper json;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private final TestPushServices services = new TestPushServices();

	private PushProperties keys = new PushProperties(KEYS.publicKey(), KEYS.privateKey());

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
		this.jdbc.update("delete from notifications");
		this.jdbc.update("delete from notification_preferences");
		this.jdbc.update("delete from push_subscriptions");
		this.farms.deleteAll();
	}

	@Test
	void aUserWithoutABrowserHasNothingToSend() {
		turnOn(this.farms.farmer(), LAPTOP);
		news("offer:1");

		assertThat(statuses()).isEmpty();
	}

	@Test
	void sendsOneMessageToEachBrowserOfTheUser() {
		turnOn(this.me, PHONE);
		turnOn(this.me, LAPTOP);
		turnOn(this.farms.farmer(), PHONE + "-of-somebody-else");
		news("offer:1");
		news("offer:1");
		runAfter(Duration.ZERO);
		runAfter(Duration.ofMinutes(1));

		assertThat(this.services.calledAddresses()).containsExactlyInAnyOrder(PHONE, LAPTOP);
		assertThat(statuses()).containsExactly("SENT");
	}

	@Test
	void provesThatTheMessageIsFromUs() throws ParseException, JOSEException {
		turnOn(this.me, LAPTOP);
		news("offer:1");
		runAfter(Duration.ZERO);

		MockClientHttpRequest request = this.services.requests.getFirst();
		assertThat(request.getMethod()).isEqualTo(HttpMethod.POST);
		assertThat(request.getHeaders().getFirst("Content-Encoding")).isEqualTo("aes128gcm");
		assertThat(request.getHeaders().getFirst("TTL")).isEqualTo("86400");
		String authorization = request.getHeaders().getFirst("Authorization");
		assertThat(authorization).startsWith("vapid t=").endsWith(", k=" + KEYS.publicKey());

		SignedJWT token = SignedJWT.parse(authorization.substring("vapid t=".length(), authorization.indexOf(',')));
		assertThat(token.verify(new ECDSAVerifier(this.keys.pair().toPublicJWK()))).isTrue();
		assertThat(token.getJWTClaimsSet().getAudience()).containsExactly("https://updates.push.services.mozilla.com");
		assertThat(token.getJWTClaimsSet().getSubject()).isEqualTo("mailto:test@agritech.example");
		assertThat(token.getJWTClaimsSet().getExpirationTime().toInstant())
			.isBetween(Instant.now().plus(Duration.ofHours(1)), Instant.now().plus(Duration.ofHours(24)));
	}

	@Test
	void forgetsABrowserThatIsGone() {
		turnOn(this.me, PHONE);
		turnOn(this.me, LAPTOP);
		this.services.answers.put(PHONE, 410);
		news("offer:1");
		runAfter(Duration.ZERO);
		assertThat(statuses()).containsExactly("SENT");
		assertThat(browsers()).containsExactly(LAPTOP);

		// The last one is gone too: nobody is left to tell
		this.services.answers.put(LAPTOP, 404);
		news("offer:2");
		runAfter(Duration.ZERO);
		assertThat(statuses()).containsExactly("SENT", "SKIPPED");
		assertThat(browsers()).isEmpty();
	}

	/** One browser that works is enough: the others do not get it again and again. */
	@Test
	void isSentWhenOneBrowserTookIt() {
		turnOn(this.me, PHONE);
		turnOn(this.me, LAPTOP);
		this.services.answers.put(PHONE, 500);
		news("offer:1");
		runAfter(Duration.ZERO);

		assertThat(statuses()).containsExactly("SENT");
		assertThat(browsers()).hasSize(2);
	}

	@Test
	void triesAgainLaterWithoutTheAddressInTheLog(CapturedOutput output) {
		turnOn(this.me, PHONE);
		this.services.answers.put(PHONE, 429);
		news("offer:1");
		runAfter(Duration.ZERO);
		assertThat(statuses()).containsExactly("WAITING");
		assertThat(lastError()).isEqualTo("Http429");

		this.services.answers.put(PHONE, TestPushServices.NOT_REACHABLE);
		runAfter(Duration.ofSeconds(90));
		assertThat(lastError()).isEqualTo("IOException");

		this.services.answers.remove(PHONE);
		runAfter(Duration.ofMinutes(10));
		assertThat(statuses()).containsExactly("SENT");
		assertThat(output).contains("PUSH").doesNotContain("fcm.googleapis.com").doesNotContain("test%2Fphone");
	}

	/** A redirect could lead into our own network, so it is only a failure. */
	@Test
	void neverFollowsAnotherAddress() {
		turnOn(this.me, PHONE);
		this.services.answers.put(PHONE, 307);
		news("offer:1");
		// Saved before the rules, or by hand
		turnOn(this.me, "https://localhost/internal");
		runAfter(Duration.ZERO);

		assertThat(this.services.calledAddresses()).containsExactly(PHONE);
		assertThat(lastError()).isEqualTo("Http307");
		assertThat(browsers()).containsExactly(PHONE);
	}

	@Test
	void skipsWhatTheUserReadOrDoesNotWantAnyMore() {
		turnOn(this.me, PHONE);
		news("offer:read");
		this.jdbc.update("update notifications set read_at = now()");
		news("offer:switched-off");
		choose(true, false);
		runAfter(Duration.ZERO);
		choose(true, true);
		news("offer:old");
		runAfter(Duration.ofHours(25));

		assertThat(statuses()).containsExactly("SKIPPED", "SKIPPED", "SKIPPED");
		assertThat(this.services.requests).isEmpty();
	}

	@Test
	void aTypeThatIsOffSendsNothing() {
		turnOn(this.me, PHONE);
		choose(true, false);
		news("offer:1");
		choose(false, true);
		news("offer:2");

		assertThat(statuses()).isEmpty();
	}

	@Test
	void aSuspendedAccountGetsNothing() {
		turnOn(this.me, PHONE);
		news("offer:1");
		this.jdbc.update("update users set status = 'SUSPENDED' where id = ?", this.me);
		runAfter(Duration.ZERO);

		assertThat(statuses()).containsExactly("SKIPPED");
		assertThat(this.services.requests).isEmpty();
	}

	@Test
	void aServerWithoutKeysSendsNothing() {
		turnOn(this.me, PHONE);
		news("offer:1");
		this.keys = new PushProperties("", "");
		runAfter(Duration.ZERO);

		assertThat(statuses()).containsExactly("SKIPPED");
	}

	/** The limit of ten is only for emails, and each job takes only its own rows. */
	@Test
	void emailAndPushDoNotGetInEachOthersWay() {
		turnOn(this.me, PHONE);
		this.jdbc.update("""
				insert into notification_preferences (user_id, type, in_app_enabled, email_enabled)
				values (?, 'OFFER_UPDATE', true, true)
				""", this.me);
		for (int i = 0; i < DeliveryRules.MOST_PER_DAY + 1; i++) {
			news("offer:" + i);
		}
		runAfter(Duration.ZERO);

		assertThat(this.services.requests).hasSize(DeliveryRules.MOST_PER_DAY + 1);
		assertThat(this.jdbc.queryForList("select distinct status from notification_deliveries where channel = 'EMAIL'",
				String.class))
			.containsExactly("WAITING");
		List<String> sent = new ArrayList<>();
		new EmailDeliveryService(runner(Duration.ZERO), this.deliveries, new UnsubscribeService(null, null, mail()) {
			@Override
			StopLinks linksFor(long userId) {
				return new StopLinks("https://agritech.example/stop", "https://agritech.example/stop");
			}
		}, this.accounts, new EmailSender() {
			@Override
			public void send(Email email) {
				throw new UnsupportedOperationException();
			}

			@Override
			public void sendAndWait(Email email) {
				sent.add(email.subject());
			}
		}, mail()).sendDue();
		assertThat(sent).hasSize(DeliveryRules.MOST_PER_DAY);
	}

	private void turnOn(long userId, String endpoint) {
		this.subscriptions.save(userId, endpoint, TestPushKeys.make().publicKey(), TestPushKeys.base64(new byte[16]));
	}

	private void choose(boolean inApp, boolean push) {
		this.jdbc.update("""
				insert into notification_preferences (user_id, type, in_app_enabled, push_enabled)
				values (?, 'OFFER_UPDATE', ?, ?)
				on conflict (user_id, type) do update
				set in_app_enabled = excluded.in_app_enabled, push_enabled = excluded.push_enabled
				""", this.me, inApp, push);
	}

	private void news(String eventKey) {
		new TransactionTemplate(this.transactionManager)
			.executeWithoutResult((status) -> this.notifications.send(new NewNotification(this.me,
					NotificationType.OFFER_UPDATE, Map.of("result", "ACCEPTED"), "/market/orders/5", eventKey)));
	}

	/** Runs the job as if this much time had passed. */
	private void runAfter(Duration time) {
		PushClient client = new PushClient(RestClient.builder().requestFactory(this.services), this.keys, mail());
		new PushDeliveryService(runner(time), this.subscriptions, this.accounts, client, this.keys, this.json)
			.sendDue();
	}

	private DeliveryRunner runner(Duration time) {
		return new DeliveryRunner(this.deliveries, this.preferences,
				Clock.fixed(Instant.now().plus(time), ZoneOffset.UTC));
	}

	private static MailProperties mail() {
		return new MailProperties("", 587, "", "", true, "test@agritech.example", URI.create("http://localhost:5173"));
	}

	private List<String> statuses() {
		return this.jdbc.queryForList("select status from notification_deliveries order by id", String.class);
	}

	private String lastError() {
		return this.jdbc.queryForObject("select last_error from notification_deliveries", String.class);
	}

	private List<String> browsers() {
		return this.jdbc.queryForList("select endpoint from push_subscriptions where user_id = ?", String.class,
				this.me);
	}

	/** Takes every message, or answers with the status in {@link #answers}. */
	private static final class TestPushServices implements ClientHttpRequestFactory {

		private static final int NOT_REACHABLE = -1;

		private final Map<String, Integer> answers = new HashMap<>();

		private final List<MockClientHttpRequest> requests = new ArrayList<>();

		@Override
		public ClientHttpRequest createRequest(URI uri, HttpMethod method) {
			int answer = this.answers.getOrDefault(uri.toString(), 201);
			MockClientHttpRequest request = new MockClientHttpRequest(method, uri) {
				@Override
				protected ClientHttpResponse executeInternal() throws IOException {
					if (answer == NOT_REACHABLE) {
						throw new IOException("No connection to " + uri);
					}
					return new MockClientHttpResponse(new byte[0], HttpStatusCode.valueOf(answer));
				}
			};
			this.requests.add(request);
			return request;
		}

		private List<String> calledAddresses() {
			return this.requests.stream().map((request) -> request.getURI().toString()).toList();
		}

	}

}
