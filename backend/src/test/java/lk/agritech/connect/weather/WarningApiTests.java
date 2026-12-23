package lk.agritech.connect.weather;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Official warnings (ATC-035) from the outside, with real tokens and a real database.
 * Made-up warnings only.
 */
@IntegrationTest
@AutoConfigureMockMvc
class WarningApiTests {

	private static final String PATH = "/api/weather/warnings";

	private static final String KANDY = PATH + "?districtId=4";

	private static final String ADMIN_PATH = "/api/admin/weather/warnings";

	private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final ListAppender<ILoggingEvent> audit = new ListAppender<>();

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void startEmpty() {
		this.jdbc.update("delete from weather_warnings");
		this.audit.start();
		auditLogger().addAppender(this.audit);
	}

	@AfterEach
	void cleanUp() {
		auditLogger().detachAppender(this.audit);
		this.jdbc.update("update districts set is_active = true");
		this.jdbc.update("delete from weather_warnings");
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(KANDY).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.get().uri(ADMIN_PATH).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void onlyAdministratorsMayEnterChangeOrListWarnings() {
		long id = add(warning());

		assertThat(send("GET", ADMIN_PATH, null, "FARMER")).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send("POST", ADMIN_PATH, warning(), "FARMER")).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send("PUT", ADMIN_PATH + "/" + id, with("version", 0, "reason", "x"), "FARMER"))
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send("POST", ADMIN_PATH + "/" + id + "/end", Map.of("reason", "x"), "FARMER"))
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send("GET", KANDY, null, "BUYER")).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void farmersSeeTheWarningsOfTheirDistrictWithSourceAndTimes() {
		add(warning());

		MvcTestResult result = send("GET", KANDY, null, "FARMER");

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.length()").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$[0].source").isEqualTo("DEPT_OF_METEOROLOGY");
		assertThat(result).bodyJson().extractingPath("$[0].severity").isEqualTo("WATCH");
		assertThat(result).bodyJson().extractingPath("$[0].titleSi").isEqualTo("තද වැසි");
		assertThat(result).bodyJson()
			.extractingPath("$[0].issuedAt")
			.isEqualTo(NOW.minus(Duration.ofHours(1)).toString());
		assertThat(result).bodyJson()
			.extractingPath("$[0].validUntil")
			.isEqualTo(NOW.plus(Duration.ofHours(5)).toString());
		assertThat(titles("/api/weather/warnings?districtId=1")).isEmpty();
	}

	@Test
	void theMostSevereComesFirstThenTheNewest() {
		add(with("titleEn", "Old watch", "issuedAt", NOW.minus(Duration.ofHours(3)).toString()));
		add(with("titleEn", "Advisory", "severity", "ADVISORY"));
		add(with("titleEn", "New watch"));
		add(with("titleEn", "Warning", "severity", "WARNING", "issuedAt", NOW.minus(Duration.ofHours(4)).toString()));

		assertThat(titles(KANDY)).containsExactly("Warning", "New watch", "Old watch", "Advisory");
	}

	@Test
	void aWarningThatIsOverIsHiddenFromFarmersButStaysInTheAdminList() {
		long id = add(warning());
		this.jdbc.update("update weather_warnings set valid_until = now() - interval '1 minute' where id = ?", id);

		assertThat(titles(KANDY)).isEmpty();
		MvcTestResult list = send("GET", ADMIN_PATH, null, "ADMIN");
		assertThat(list).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
		assertThat(list).bodyJson().extractingPath("$.items[0].active").isEqualTo(false);
		assertThat(correct(id, with("titleEn", "Changed", "reason", "Typing mistake"))).hasStatus(HttpStatus.CONFLICT);
		assertThat(end(id, "Cancelled")).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void theAdminListHasPagesNewestFirst() {
		add(with("titleEn", "Older", "issuedAt", NOW.minus(Duration.ofHours(2)).toString()));
		add(with("titleEn", "Newer"));

		MvcTestResult second = send("GET", ADMIN_PATH + "?page=1&size=1", null, "ADMIN");

		assertThat(second).bodyJson().extractingPath("$.items[0].titleEn").isEqualTo("Older");
		assertThat(second).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "?districtId=0" })
	void farmersMustChooseADistrict(String query) {
		assertThat(send("GET", PATH + query, null, "FARMER")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void anUnknownDistrictOrWarningIs404() {
		assertThat(send("GET", PATH + "?districtId=99", null, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(correct(999999, with("reason", "x"))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(end(999999, "x")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@ParameterizedTest
	@ValueSource(strings = { "severity", "titleEn", "titleSi", "messageEn", "messageSi", "issuedAt", "validUntil",
			"districtIds" })
	void everyFieldButTheLinkIsNeeded(String field) {
		Map<String, Object> body = warning();
		body.remove(field);

		assertInvalid(send("POST", ADMIN_PATH, body, "ADMIN"), field);
	}

	@ParameterizedTest
	@CsvSource({ "titleSi,'  '", "sourceUrl,javascript:alert(1)", "issuedAt,2999-01-01T00:00:00Z",
			"validUntil,2020-01-01T00:00:00Z" })
	void refusesAWrongValue(String field, String value) {
		Map<String, Object> body = with(field, value);
		if (field.equals("issuedAt")) {
			body.put("validUntil", "2999-01-02T00:00:00Z");
		}

		assertInvalid(send("POST", ADMIN_PATH, body, "ADMIN"), field);
	}

	@Test
	void onlyActiveDistrictsCanBeChosenButAWarningKeepsItsOwn() {
		long id = add(warning());
		this.jdbc.update("update districts set is_active = false where id = 4");

		assertInvalid(send("POST", ADMIN_PATH, warning(), "ADMIN"), "districtIds");
		assertInvalid(send("POST", ADMIN_PATH, with("districtIds", List.of(99)), "ADMIN"), "districtIds");
		assertThat(correct(id, with("titleEn", "Changed", "reason", "Typing mistake"))).hasStatusOk();
	}

	@Test
	void theDatabaseRefusesAnUnsupportedSource() {
		add(warning());

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.jdbc.update("update weather_warnings set source = 'SOME_BLOG'"))
			.withMessageContaining("weather_warnings_source_check");
	}

	@Test
	void aCorrectionShowsAtOnceAndIsAudited() {
		long id = add(warning());
		this.audit.list.clear();

		MvcTestResult result = correct(id,
				with("titleEn", "Very heavy rain", "districtIds", List.of(1), "reason", " Wrong district "));

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.districtIds[0]").isEqualTo(1);
		assertThat(titles(KANDY)).isEmpty();
		assertThat(titles(PATH + "?districtId=1")).containsExactly("Very heavy rain");
		assertThat(this.audit.list).singleElement()
			.satisfies((event) -> assertThat(event.getKeyValuePairs().toString()).contains("WEATHER_WARNING_CORRECTED",
					"reason=\"Wrong district\"", "titleEn=Heavy rain", "titleEn=Very heavy rain", "actorId=\"7\""));
	}

	@Test
	void aCorrectionNeedsAReasonAndAChange() {
		long id = add(warning());

		assertInvalid(correct(id, with("titleEn", "Changed")), "reason");
		assertThat(correct(id, with("reason", "No change"))).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void aCorrectionFromAnOldFormIsRefusedSoNoChangeIsLost() {
		long id = add(warning());
		assertThat(correct(id, with("districtIds", List.of(4, 6, 1), "reason", "One more district"))).hasStatusOk()
			.bodyJson()
			.extractingPath("$.version")
			.isEqualTo(1);
		this.audit.list.clear();

		MvcTestResult old = correct(id, with("titleEn", "Heavy rains", "reason", "Typing mistake"));

		assertThat(old).hasStatus(HttpStatus.CONFLICT);
		assertThat(titles(PATH + "?districtId=1")).containsExactly("Heavy rain");
		assertThat(this.audit.list).isEmpty();
		assertThat(correct(id, with("titleEn", "Heavy rains", "districtIds", List.of(4, 6, 1), "version", 1, "reason",
				"Typing mistake")))
			.hasStatusOk();
		assertThat(titles(PATH + "?districtId=1")).containsExactly("Heavy rains");
	}

	@Test
	void aCorrectionNeedsTheVersion() {
		long id = add(warning());
		Map<String, Object> body = with("titleEn", "Changed", "reason", "Typing mistake");
		body.put("version", null);

		assertInvalid(correct(id, body), "version");
	}

	@Test
	void endingHidesItAtOnceAndIsAudited() {
		long id = add(warning());
		this.audit.list.clear();

		assertInvalid(end(id, " "), "reason");
		assertThat(end(id, "Cancelled by the department")).hasStatusOk()
			.bodyJson()
			.extractingPath("$.active")
			.isEqualTo(false);

		assertThat(titles(KANDY)).isEmpty();
		assertThat(end(id, "Again")).hasStatus(HttpStatus.CONFLICT);
		assertThat(this.audit.list).singleElement()
			.satisfies((event) -> assertThat(event.getKeyValuePairs().toString()).contains("WEATHER_WARNING_ENDED",
					"Cancelled by the department"));
	}

	private static Logger auditLogger() {
		return (Logger) LoggerFactory.getLogger("audit.weather");
	}

	/** A made-up warning for Kandy and Nuwara Eliya. */
	private static Map<String, Object> warning() {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("severity", "WATCH");
		body.put("titleEn", "Heavy rain");
		body.put("titleSi", "තද වැසි");
		body.put("messageEn", "Test message.");
		body.put("messageSi", "පරීක්ෂණ පණිවිඩය.");
		body.put("issuedAt", NOW.minus(Duration.ofHours(1)).toString());
		body.put("validUntil", NOW.plus(Duration.ofHours(5)).toString());
		body.put("districtIds", List.of(4, 6));
		return body;
	}

	private static Map<String, Object> with(Object... changes) {
		Map<String, Object> body = warning();
		for (int i = 0; i < changes.length; i += 2) {
			body.put((String) changes[i], changes[i + 1]);
		}
		return body;
	}

	private long add(Map<String, Object> body) {
		assertThat(send("POST", ADMIN_PATH, body, "ADMIN")).hasStatus(HttpStatus.CREATED);
		return this.jdbc.queryForObject("select max(id) from weather_warnings", Long.class);
	}

	/** Version 0 is a warning that nobody changed yet, unless the body says otherwise. */
	private MvcTestResult correct(long id, Map<String, Object> body) {
		if (!body.containsKey("version")) {
			body.put("version", 0);
		}
		return send("PUT", ADMIN_PATH + "/" + id, body, "ADMIN");
	}

	private MvcTestResult end(long id, String reason) {
		return send("POST", ADMIN_PATH + "/" + id + "/end", Map.of("reason", reason), "ADMIN");
	}

	/** The English titles of the warnings a farmer sees, in order. */
	private List<String> titles(String uri) {
		MvcTestResult result = send("GET", uri, null, "FARMER");
		assertThat(result).hasStatusOk();
		return JSON.readTree(result.getResponse().getContentAsByteArray())
			.valueStream()
			.map((warning) -> warning.get("titleEn").asString())
			.toList();
	}

	private static void assertInvalid(MvcTestResult result, String field) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo(field);
	}

	private MvcTestResult send(String method, String uri, Object body, String role) {
		String token = this.issuer.issue(7L, Set.of(role)).value();
		var request = switch (method) {
			case "GET" -> this.mvc.get();
			case "POST" -> this.mvc.post();
			case "PUT" -> this.mvc.put();
			default -> throw new IllegalArgumentException(method);
		};
		var spec = request.uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		if (body != null) {
			spec = spec.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body));
		}
		return spec.exchange();
	}

}
