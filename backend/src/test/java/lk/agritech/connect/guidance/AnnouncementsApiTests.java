package lk.agritech.connect.guidance;

import java.io.UnsupportedEncodingException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.audit.AuditTestRows;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Announcements (ATC-095) from the administrator to the user: real tokens, the whole
 * security filter chain and a real database. People and announcements are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class AnnouncementsApiTests {

	private static final String ADMIN = "/api/admin/announcements";

	private static final String MINE = "/api/guidance/announcements";

	private static final int KANDY = 4;

	private static final int GALLE = 7;

	private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Colombo"));

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData people;

	private long admin;

	/** A farmer with Kandy in the profile */
	private long farmer;

	@BeforeEach
	void createTestData() {
		this.people = new FarmsTestData(this.jdbc);
		deleteAll();
		this.admin = this.people.farmer();
		this.farmer = this.people.farmer();
		this.jdbc.update("insert into farmer_profiles (user_id, district_id) values (?, ?)", this.farmer, KANDY);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from announcements");
		this.jdbc.update("delete from buyer_profiles");
		this.people.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(ADMIN).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.get().uri(MINE).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "DEALER", "OFFICER" })
	void onlyAdministratorsPublish(String role) {
		long id = publish(everyone("News"));

		assertThat(send(HttpMethod.GET, ADMIN, null, this.farmer, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, ADMIN, everyone("Test"), this.farmer, role)).hasStatus(HttpStatus.FORBIDDEN);
		// A complete correction: a wrong one is a 400 before the role is checked
		assertThat(send(HttpMethod.PUT, ADMIN + "/" + id, correction("Test", 0), this.farmer, role))
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, ADMIN + "/" + id + "/end", "{\"reason\": \"Test\"}", this.farmer, role))
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(titlesFor(this.farmer)).containsExactly("News");
	}

	@Test
	void aUserSeesOnlyWhatIsForTheirRoleAndDistrict() {
		publish(everyone("All"));
		publish(json("Farmers", "\"FARMER\"", "", TODAY, TODAY));
		publish(json("Buyers", "\"BUYER\"", "", TODAY, TODAY));
		publish(json("Kandy", "null", KANDY + ", " + GALLE, TODAY, TODAY));
		publish(json("Galle", "null", "" + GALLE, TODAY, TODAY));
		publish(json("Farmers in Kandy", "\"FARMER\"", "" + KANDY, TODAY, TODAY));
		publish(json("Buyers in Kandy", "\"BUYER\"", "" + KANDY, TODAY, TODAY));
		publish(json("Farmers in Galle", "\"FARMER\"", "" + GALLE, TODAY, TODAY));

		assertThat(titlesFor(this.farmer, "FARMER")).containsExactly("Farmers in Kandy", "Kandy", "Farmers", "All");
		// No district in a profile, and no role yet
		assertThat(titlesFor(this.admin, "BUYER")).containsExactly("Buyers", "All");
		assertThat(titlesFor(this.admin)).containsExactly("All");
		// A farmer who also buys sees both
		assertThat(titlesFor(this.farmer, "FARMER", "BUYER")).contains("Buyers in Kandy", "Farmers in Kandy");
	}

	@Test
	void theDistrictOfEveryProfileCounts() {
		this.jdbc.update("insert into buyer_profiles (user_id, district_id) values (?, ?)", this.admin, GALLE);
		publish(json("Galle", "null", "" + GALLE, TODAY, TODAY));
		publish(json("Buyers in Kandy", "\"BUYER\"", "" + KANDY, TODAY, TODAY));

		// The district of a buyer is in the buyer profile, not in a farmer profile
		assertThat(titlesFor(this.admin, "BUYER")).containsExactly("Galle");
	}

	@Test
	void itIsShownFromTheFirstToTheLastDay() {
		publish(json("Tomorrow", "null", "", TODAY.plusDays(1), TODAY.plusDays(2)));
		long id = publish(everyone("Now"));
		assertThat(titlesFor(this.farmer, "FARMER")).containsExactly("Now");
		assertThat(states()).containsExactly("PLANNED", "SHOWN");

		this.jdbc.update("update announcements set starts_on = ?, ends_on = ? where id = ?", TODAY.minusDays(3),
				TODAY.minusDays(1), id);
		assertThat(titlesFor(this.farmer, "FARMER")).isEmpty();
		assertThat(states()).containsExactly("PLANNED", "OVER");
		assertThat(correct(id, "Again", 0)).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void anEndedOneIsGoneForUsersButStaysInTheList() {
		long id = publish(everyone("Wrong"));

		assertThat(end(id)).hasStatusOk().bodyJson().extractingPath("$.state").isEqualTo("OVER");
		assertThat(titlesFor(this.farmer, "FARMER")).isEmpty();
		assertThat(states()).containsExactly("OVER");
		assertThat(end(id)).hasStatus(HttpStatus.CONFLICT);
		assertThat(correct(id, "Again", 1)).hasStatus(HttpStatus.CONFLICT);
		assertThat(end(999_999)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void publishingCorrectingAndEndingAreInTheAuditHistory() {
		long id = publish(everyone("News"));
		assertThat(correct(id, "Better news", 0)).hasStatusOk();
		assertThat(end(id)).hasStatusOk();

		assertThat(new AuditTestRows(this.jdbc).of("announcements", id)).satisfiesExactly((published) -> {
			assertThat(published.actorId()).isEqualTo(this.admin);
			assertThat(published.action()).isEqualTo("ANNOUNCEMENT_PUBLISHED");
			assertThat(published.reason()).isNull();
			assertThat(published.after()).contains("News");
		}, (corrected) -> {
			assertThat(corrected.action()).isEqualTo("ANNOUNCEMENT_CORRECTED");
			assertThat(corrected.reason()).isEqualTo("Test");
			assertThat(corrected.before()).contains("News").doesNotContain("Better news");
			assertThat(corrected.after()).contains("Better news");
		}, (ended) -> {
			assertThat(ended.action()).isEqualTo("ANNOUNCEMENT_ENDED");
			assertThat(ended.reason()).isEqualTo("Test");
			assertThat(ended.before()).contains("endsOn");
			assertThat(ended.after()).contains("endedAt");
		});
	}

	@Test
	void aCorrectionFromAnOldFormIsRefused() {
		long id = publish(json("Old title", "\"FARMER\"", "" + KANDY, TODAY, TODAY));

		MvcTestResult corrected = correct(id, "New title", 0);
		assertThat(corrected).hasStatusOk().bodyJson().extractingPath("$.version").isEqualTo(1);
		assertThat(corrected).bodyJson().extractingPath("$.role").isNull();
		assertThat(corrected).bodyJson().extractingPath("$.districtIds").isEqualTo(List.of());
		// Another administrator still has version 0 open
		assertThat(correct(id, "Other title", 0)).hasStatus(HttpStatus.CONFLICT);
		assertThat(correct(id, "New title", 1)).hasStatus(HttpStatus.CONFLICT);
		assertThat(titlesFor(this.farmer, "FARMER")).containsExactly("New title");
	}

	@Test
	void wrongFieldsAreRefused() {
		assertThat(fieldsOf(create("{}"))).containsExactlyInAnyOrder("titleEn", "titleSi", "textEn", "textSi",
				"districtIds", "startsOn", "endsOn");
		assertThat(fieldsOf(create(json("Test", "null", "99", TODAY.minusDays(1), TODAY))))
			.containsExactlyInAnyOrder("startsOn", "districtIds");
		assertThat(fieldsOf(create(json("Test", "null", "", TODAY, TODAY.plusYears(2))))).containsExactly("endsOn");
		assertThat(fieldsOf(create(json("a".repeat(201), "null", "", TODAY, TODAY)))).containsExactly("titleEn");
		assertThat(create(json("Test", "\"ADMIN\"", "", TODAY, TODAY))).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(states()).isEmpty();
	}

	private long publish(String json) {
		MvcTestResult result = create(json);
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return ((Number) read(result, "$.id")).longValue();
	}

	private MvcTestResult create(String json) {
		return send(HttpMethod.POST, ADMIN, json, this.admin, "ADMIN");
	}

	private MvcTestResult correct(long id, String title, int version) {
		return send(HttpMethod.PUT, ADMIN + "/" + id, correction(title, version), this.admin, "ADMIN");
	}

	/** Makes it an announcement for everyone, with this title. */
	private static String correction(String title, int version) {
		return everyone(title).replaceFirst("\\{", "{\"version\": " + version + ", \"reason\": \"Test\", ");
	}

	private MvcTestResult end(long id) {
		return send(HttpMethod.POST, ADMIN + "/" + id + "/end", "{\"reason\": \"Test\"}", this.admin, "ADMIN");
	}

	private List<String> titlesFor(long userId, String... roles) {
		MvcTestResult result = send(HttpMethod.GET, MINE, null, userId, roles);
		assertThat(result).hasStatusOk();
		return read(result, "$[*].titleEn");
	}

	private List<String> states() {
		return read(send(HttpMethod.GET, ADMIN, null, this.admin, "ADMIN"), "$.items[*].state");
	}

	private static List<String> fieldsOf(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		return read(result, "$.errors[*].field");
	}

	private static String everyone(String title) {
		return json(title, "null", "", TODAY, TODAY);
	}

	/** The role is JSON, so a text needs its own quotes. */
	private static String json(String title, String role, String districtIds, LocalDate startsOn, LocalDate endsOn) {
		return """
				{"titleEn": "%s", "titleSi": "පරීක්ෂණය", "textEn": "Test text.", "textSi": "පරීක්ෂණ පෙළ.", "role": %s,
				 "districtIds": [%s], "startsOn": "%s", "endsOn": "%s"}
				""".formatted(title, role, districtIds, startsOn, endsOn);
	}

	private MvcTestResult send(HttpMethod method, String uri, String json, long userId, String... roles) {
		String token = this.issuer.issue(userId, Set.of(roles)).value();
		var request = this.mvc.method(method).uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		if (json != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return request.exchange();
	}

	private static <T> T read(MvcTestResult result, String path) {
		try {
			return JsonPath.read(result.getResponse().getContentAsString(), path);
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
