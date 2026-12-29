package lk.agritech.connect.notifications;

import java.util.List;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** The browsers that get push messages (ATC-088). Made-up people and addresses only. */
@IntegrationTest
@AutoConfigureMockMvc
class PushSubscriptionsApiTests {

	private static final TestPushKeys SERVER = TestPushKeys.make();

	private static final String BROWSER_KEY = TestPushKeys.make().publicKey();

	private static final String PATH = "/api/notifications/push-subscriptions";

	private static final String PHONE = "https://fcm.googleapis.com/fcm/send/test-phone";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long me;

	private long someoneElse;

	@DynamicPropertySource
	static void keys(DynamicPropertyRegistry registry) {
		registry.add("agritech.push.public-key", SERVER::publicKey);
		registry.add("agritech.push.private-key", SERVER::privateKey);
	}

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.me = this.farms.farmer();
		this.someoneElse = this.farms.farmer();
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from push_subscriptions");
		this.farms.deleteAll();
	}

	@Test
	void givesThePublicKeyButNeverThePrivateOne() {
		MvcTestResult result = this.mvc.get()
			.uri("/api/notifications/push-key")
			.header(HttpHeaders.AUTHORIZATION, bearer(this.me))
			.exchange();

		assertThat(result).bodyJson().extractingPath("$").asMap().containsOnlyKeys("publicKey");
		assertThat(result).bodyJson().extractingPath("$.publicKey").isEqualTo(SERVER.publicKey());
	}

	@Test
	void savesABrowserOnce() {
		assertThat(save(this.me, PHONE)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(save(this.me, PHONE)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(browsersOf(this.me)).containsExactly(PHONE);
	}

	/** Two people with one phone: the news of the first never shows for the second. */
	@Test
	void aBrowserBelongsToTheLastUserWhoSwitchedItOn() {
		save(this.me, PHONE);
		save(this.someoneElse, PHONE);

		assertThat(browsersOf(this.me)).isEmpty();
		assertThat(browsersOf(this.someoneElse)).containsExactly(PHONE);
	}

	@Test
	void forgetsOnlyMyOwnBrowser() {
		save(this.me, PHONE);

		assertThat(delete(this.someoneElse, PHONE)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(browsersOf(this.me)).containsExactly(PHONE);

		assertThat(delete(this.me, PHONE)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(delete(this.me, PHONE)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(browsersOf(this.me)).isEmpty();
	}

	@Test
	void keepsTheTenNewestBrowsers() {
		save(this.someoneElse, PHONE + "-other");
		for (int i = 1; i <= 10; i++) {
			save(this.me, PHONE + i);
		}
		// Used again, so the second is now the oldest
		save(this.me, PHONE + 1);
		save(this.me, PHONE + 11);

		assertThat(browsersOf(this.me)).hasSize(10).contains(PHONE + 1, PHONE + 11).doesNotContain(PHONE + 2);
		assertThat(browsersOf(this.someoneElse)).hasSize(1);
	}

	@Test
	void refusesAnotherAddressAndWrongKeys() {
		assertThat(save(this.me, "https://example.com/test")).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.containsExactly("endpoint");
		assertThat(send(HttpMethod.POST, this.me, body("https://localhost/x", TestPushKeys.notOnTheCurve(), "dGVzdA")))
			.hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.containsExactly("endpoint", "keys.p256dh", "keys.auth");
		for (String body : List.of("{}", "{\"endpoint\": \"" + PHONE + "\"}",
				"{\"endpoint\": \"" + PHONE + "\", \"keys\": {}}", body(PHONE + "x".repeat(2000), BROWSER_KEY, "a"))) {
			assertThat(send(HttpMethod.POST, this.me, body)).hasStatus(HttpStatus.BAD_REQUEST);
		}
		assertThat(browsersOf(this.me)).isEmpty();
	}

	@Test
	void needsASignedInUser() {
		assertThat(this.mvc.get().uri("/api/notifications/push-key")).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.post().uri(PATH).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private MvcTestResult save(long userId, String endpoint) {
		return send(HttpMethod.POST, userId, body(endpoint, BROWSER_KEY, TestPushKeys.base64(new byte[16])));
	}

	private MvcTestResult delete(long userId, String endpoint) {
		return send(HttpMethod.DELETE, userId, "{\"endpoint\": \"" + endpoint + "\"}");
	}

	private MvcTestResult send(HttpMethod method, long userId, String body) {
		return this.mvc.method(method)
			.uri(PATH)
			.header(HttpHeaders.AUTHORIZATION, bearer(userId))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	/** As toJSON() of a browser gives it, with a field that we do not use. */
	private static String body(String endpoint, String key, String secret) {
		return "{\"endpoint\": \"" + endpoint + "\", \"expirationTime\": null, \"keys\": {\"p256dh\": \"" + key
				+ "\", \"auth\": \"" + secret + "\"}}";
	}

	private List<String> browsersOf(long userId) {
		return this.jdbc.queryForList("select endpoint from push_subscriptions where user_id = ?", String.class,
				userId);
	}

	private String bearer(long userId) {
		return "Bearer " + this.issuer.issue(userId, Set.of("FARMER")).value();
	}

}
