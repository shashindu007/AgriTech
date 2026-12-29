package lk.agritech.connect.notifications;

import java.util.List;
import java.util.Map;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Which notifications a user wants (ATC-086). Made-up people only. */
@IntegrationTest
@AutoConfigureMockMvc
class PreferencesApiTests {

	private static final String PATH = "/api/notifications/preferences";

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
		this.jdbc.update("delete from notifications");
		this.jdbc.update("delete from notification_preferences");
		this.farms.deleteAll();
	}

	@Test
	void everythingIsOnUntilTheUserChooses() {
		MvcTestResult mine = get(this.me);

		assertThat(mine).hasStatusOk();
		assertThat(mine).bodyJson()
			.extractingPath("$.items[*].type")
			.asArray()
			.hasSize(NotificationType.values().length);
		assertThat(mine).bodyJson().extractingPath("$.items[*].inApp").asArray().containsOnly(true);
	}

	@Test
	void aSwitchedOffTypeIsNotSentToThisUserOnly() {
		assertThat(put(choice("OFFER_UPDATE", false))).hasStatusOk();

		assertThat(send(this.me, NotificationType.OFFER_UPDATE)).isEqualTo(SendResult.SWITCHED_OFF);
		assertThat(send(this.me, NotificationType.ORDER_STATUS)).isEqualTo(SendResult.SENT);
		assertThat(send(this.someoneElse, NotificationType.OFFER_UPDATE)).isEqualTo(SendResult.SENT);
		assertThat(savedTypes(this.me)).containsExactly("ORDER_STATUS");
		assertThat(savedTypes(this.someoneElse)).containsExactly("OFFER_UPDATE");
	}

	@Test
	void aTypeThatIsOnAgainIsSent() {
		put(choice("OFFER_UPDATE", false));
		MvcTestResult saved = put(choice("OFFER_UPDATE", true));

		assertThat(saved).bodyJson().extractingPath("$.items[*].inApp").asArray().containsOnly(true);
		assertThat(send(this.me, NotificationType.OFFER_UPDATE)).isEqualTo(SendResult.SENT);
		assertThat(send(this.me, NotificationType.OFFER_UPDATE)).isEqualTo(SendResult.ALREADY_SENT);
	}

	@Test
	void savingOneTypeKeepsTheOthers() {
		put(choice("OFFER_UPDATE", false));
		MvcTestResult saved = put(choice("CROP_REMINDER", false));

		assertThat(saved).bodyJson()
			.extractingPath("$.items[?(@.inApp == false)].type")
			.asArray()
			.containsExactlyInAnyOrder("OFFER_UPDATE", "CROP_REMINDER");
		assertThat(get(this.someoneElse)).bodyJson().extractingPath("$.items[*].inApp").asArray().containsOnly(true);
	}

	@ParameterizedTest
	@EnumSource(value = NotificationType.class, names = { "VERIFICATION_RESULT", "MODERATION" })
	void newsAboutTheOwnAccountIsAlwaysOn(NotificationType type) {
		MvcTestResult refused = put(choice("OFFER_UPDATE", false) + "," + choice(type.name(), false));

		assertThat(refused).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(refused).bodyJson().extractingPath("$.errors[0].field").isEqualTo(type.name());
		// Nothing of a refused request is saved
		assertThat(this.jdbc.queryForObject("select count(*) from notification_preferences", Integer.class)).isZero();

		// Also when a row says something else
		this.jdbc.update("insert into notification_preferences (user_id, type, in_app_enabled) values (?, ?, false)",
				this.me, type.name());
		assertThat(send(this.me, type)).isEqualTo(SendResult.SENT);
		assertThat(get(this.me)).bodyJson().extractingPath("$.items[*].inApp").asArray().containsOnly(true);
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"choices\": []}", "{\"choices\": [null]}",
			"{\"choices\": [{\"type\": \"OFFER_UPDATE\"}]}", "{\"choices\": [{\"inApp\": false}]}",
			"{\"choices\": [{\"type\": \"SOMETHING_ELSE\", \"inApp\": false}]}" })
	void anIncompleteRequestIs400(String body) {
		assertThat(putBody(body)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void nobodyElseCanUseIt() {
		assertThat(this.mvc.get().uri(PATH)).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	private SendResult send(long userId, NotificationType type) {
		return new TransactionTemplate(this.transactionManager).execute((status) -> this.notifications
			.send(new NewNotification(userId, type, Map.of(), "/market", "test:" + type)));
	}

	private List<String> savedTypes(long userId) {
		return this.jdbc.queryForList("select type from notifications where user_id = ? order by id", String.class,
				userId);
	}

	private static String choice(String type, boolean inApp) {
		return "{\"type\": \"" + type + "\", \"inApp\": " + inApp + "}";
	}

	private MvcTestResult get(long userId) {
		return this.mvc.get().uri(PATH).header(HttpHeaders.AUTHORIZATION, token(userId)).exchange();
	}

	private MvcTestResult put(String choices) {
		return putBody("{\"choices\": [" + choices + "]}");
	}

	private MvcTestResult putBody(String body) {
		return this.mvc.put()
			.uri(PATH)
			.header(HttpHeaders.AUTHORIZATION, token(this.me))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	private String token(long userId) {
		return "Bearer " + this.issuer.issue(userId, Set.of("FARMER")).value();
	}

}
