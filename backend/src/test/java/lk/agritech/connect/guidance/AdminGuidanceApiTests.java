package lk.agritech.connect.guidance;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Review and publish guidance (ATC-042) from the outside: real tokens, the whole security
 * filter chain and a real database. "Only authorised roles can publish. Content can be
 * reviewed or corrected before publishing. Source and publication date are kept."
 * <p>
 * Made-up crops and test text only, never real advice (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class AdminGuidanceApiTests {

	private static final String ADMIN_PATH = "/api/admin/guidance/articles";

	private static final String PUBLIC_PATH = "/api/guidance/articles";

	/** The signed-in administrator in these tests. */
	private static final long ADMIN_ID = 7;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private GuidanceTestData data;

	private int beans;

	@BeforeEach
	void createTestData() {
		this.data = new GuidanceTestData(this.jdbc);
		this.data.deleteAll();
		this.beans = this.data.crop("Beans", "බෝංචි");
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(ADMIN_PATH).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "OFFICER", "BUYER" })
	void onlyAdministratorsWriteReviewAndPublish(String role) {
		long id = this.data.article(GuidanceTestData.group(), "EN", "In review", null, null, "PLANTING", "IN_REVIEW");

		assertThat(send("GET", ADMIN_PATH, null, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send("POST", ADMIN_PATH, draftJson("A draft", "Test source"), role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send("POST", ADMIN_PATH + "/" + id + "/publish", null, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(status(id)).isEqualTo("IN_REVIEW");
	}

	@Test
	void aDraftIsReviewedThenPublished() {
		long id = create(draftJson("Planting test", "Test source"));
		assertThat(status(id)).isEqualTo("DRAFT");
		// Farmers never see a draft or an article in review
		assertThat(send("GET", PUBLIC_PATH + "/" + id, null, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);

		assertThat(action(id, "submit", null)).hasStatusOk()
			.bodyJson()
			.extractingPath("$.status")
			.isEqualTo("IN_REVIEW");
		assertThat(send("GET", PUBLIC_PATH + "/" + id, null, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);

		MvcTestResult published = action(id, "publish", null);

		assertThat(published).hasStatusOk().bodyJson().extractingPath("$.status").isEqualTo("PUBLISHED");
		assertThat(published).bodyJson().extractingPath("$.reviewedBy").isEqualTo((int) ADMIN_ID);
		assertThat(published).bodyJson().extractingPath("$.reviewedAt").isNotNull();
		assertThat(published).bodyJson().extractingPath("$.publishedAt").isNotNull();
		MvcTestResult forFarmers = send("GET", PUBLIC_PATH + "/" + id, null, "FARMER");
		assertThat(forFarmers).hasStatusOk().bodyJson().extractingPath("$.source.name").isEqualTo("Test source");
		// Just published, so not "Updated" (ATC-040)
		assertThat(forFarmers).bodyJson().extractingPath("$.updatedAt").isNull();
	}

	@Test
	void theWriterIsTheAuthor() {
		long id = create(draftJson("Planting test", "Test source"));

		assertThat(get(id)).bodyJson().extractingPath("$.authorId").isEqualTo((int) ADMIN_ID);
	}

	@Test
	void aDraftNeedsItsSourceBeforeReview() {
		long id = create(draftJson("No source yet", null));

		MvcTestResult result = action(id, "submit", null);

		assertThat(result).hasStatus(HttpStatus.CONFLICT).bodyJson().extractingPath("$.code").isEqualTo("CONFLICT");
		assertThat(status(id)).isEqualTo("DRAFT");
	}

	@Test
	void anArticleInReviewWithoutASourceIsNotPublished() {
		long id = create(draftJson("Planting test", "Test source"));
		action(id, "submit", null);
		// The reviewer removed the source while correcting it
		send("PUT", ADMIN_PATH + "/" + id, draftJson("Planting test", "  "), "ADMIN");

		assertThat(action(id, "publish", null)).hasStatus(HttpStatus.CONFLICT);
		assertThat(status(id)).isEqualTo("IN_REVIEW");
	}

	@Test
	void aDraftIsNotPublishedWithoutReview() {
		long id = create(draftJson("Planting test", "Test source"));

		assertThat(action(id, "publish", null)).hasStatus(HttpStatus.CONFLICT);
		assertThat(status(id)).isEqualTo("DRAFT");
	}

	@Test
	void aReviewerCanCorrectAnArticleBeforePublishing() {
		long id = create(draftJson("Planting tset", "Test source"));
		action(id, "submit", null);

		MvcTestResult result = send("PUT", ADMIN_PATH + "/" + id, draftJson("Planting test", "Test source"), "ADMIN");

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.title").isEqualTo("Planting test");
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("IN_REVIEW");
	}

	@Test
	void aReviewerSendsAnArticleBackWithWhatToFix() {
		long id = create(draftJson("Planting test", "Test source"));
		action(id, "submit", null);

		MvcTestResult result = action(id, "send-back", reason("  Add the source date.  "));

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.status").isEqualTo("DRAFT");
		assertThat(result).bodyJson().extractingPath("$.reviewNote").isEqualTo("Add the source date.");
		// Sent for review again: the old note is done with
		assertThat(action(id, "submit", null)).bodyJson().extractingPath("$.reviewNote").isNull();
	}

	@Test
	void sendingBackNeedsAReason() {
		long id = create(draftJson("Planting test", "Test source"));
		action(id, "submit", null);

		MvcTestResult result = action(id, "send-back", reason(" "));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("reason");
		assertThat(status(id)).isEqualTo("IN_REVIEW");
	}

	@Test
	void aPublishedArticleIsCorrectedNotEdited() {
		long id = publishedArticle();

		assertThat(send("PUT", ADMIN_PATH + "/" + id, draftJson("Changed", "Test source"), "ADMIN"))
			.hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void aCorrectionKeepsTheSourceAndFirstPublishDate(CapturedOutput output) {
		long id = publishedArticle();
		// As if it was published on 1 Nov
		this.jdbc.update(
				"update guidance_articles set published_at = cast(? as timestamptz), updated_at = "
						+ "cast(? as timestamptz) where id = ?",
				GuidanceTestData.PUBLISHED_AT, GuidanceTestData.PUBLISHED_AT, id);

		MvcTestResult result = action(id, "correct", correctionJson("Planting test, corrected", "Fixed a typo."));

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.status").isEqualTo("PUBLISHED");
		assertThat(result).bodyJson().extractingPath("$.publishedAt").isEqualTo("2026-11-01T02:30:00Z");
		assertThat(result).bodyJson().extractingPath("$.sourceName").isEqualTo("Test source");
		MvcTestResult forFarmers = send("GET", PUBLIC_PATH + "/" + id, null, "FARMER");
		assertThat(forFarmers).bodyJson().extractingPath("$.title").isEqualTo("Planting test, corrected");
		assertThat(forFarmers).bodyJson().extractingPath("$.publishedAt").isEqualTo("2026-11-01T02:30:00Z");
		// Farmers see that it changed after publishing (ATC-040)
		assertThat(forFarmers).bodyJson().extractingPath("$.updatedAt").isNotNull();
		assertThat(output).contains("corrected by user " + ADMIN_ID);
	}

	@Test
	void aCorrectionNeedsAReasonAndAChange() {
		long id = publishedArticle();

		assertThat(action(id, "correct", correctionJson("Planting test", " "))).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("reason");
		assertThat(action(id, "correct", correctionJson("Planting test", "No change"))).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void anArchivedArticleIsNoLongerShownToFarmers(CapturedOutput output) {
		long id = publishedArticle();

		MvcTestResult result = action(id, "archive", reason("Replaced by newer advice."));

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.status").isEqualTo("ARCHIVED");
		assertThat(send("GET", PUBLIC_PATH + "/" + id, null, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send("PUT", ADMIN_PATH + "/" + id, draftJson("Changed", "Test source"), "ADMIN"))
			.hasStatus(HttpStatus.CONFLICT);
		assertThat(output).contains("archived by user " + ADMIN_ID);
	}

	@Test
	void onlyPublishedArticlesAreArchived() {
		long id = create(draftJson("Planting test", "Test source"));

		assertThat(action(id, "archive", reason("Not needed."))).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void anUnknownCropIs400OnTheCropField() {
		String json = draftJson("Planting test", "Test source").replace("\"cropId\":" + this.beans,
				"\"cropId\":999999");

		MvcTestResult result = send("POST", ADMIN_PATH, json, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("cropId");
	}

	@Test
	void aDeactivatedCropIsNotOfferedOrAcceptedForANewArticle() {
		this.data.deactivateCrop(this.beans);

		MvcTestResult options = send("GET", ADMIN_PATH + "/form-options", null, "ADMIN");
		MvcTestResult result = send("POST", ADMIN_PATH, draftJson("Planting test", "Test source"), "ADMIN");

		assertThat(options).bodyJson().extractingPath("$.crops").asArray().isEmpty();
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("cropId");
	}

	@Test
	void anArticleKeepsItsDeactivatedCrop() {
		long draft = create(draftJson("Planting test", "Test source"));
		long published = publishedArticle();
		this.data.deactivateCrop(this.beans);

		assertThat(send("PUT", ADMIN_PATH + "/" + draft, draftJson("Changed", "Test source"), "ADMIN")).hasStatusOk();
		assertThat(action(published, "correct", correctionJson("Corrected", "Fixed a typo."))).hasStatusOk()
			.bodyJson()
			.extractingPath("$.crop.nameEn")
			.isEqualTo("Beans");
	}

	@Test
	void anArticleCannotBeChangedToADeactivatedCrop() {
		int other = this.data.crop("Test crop", null);
		this.data.deactivateCrop(other);
		long draft = create(draftJson("Planting test", "Test source"));
		String json = draftJson("Planting test", "Test source").replace("\"cropId\":" + this.beans,
				"\"cropId\":" + other);

		MvcTestResult result = send("PUT", ADMIN_PATH + "/" + draft, json, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("cropId");
	}

	@Test
	void aSourceLinkMustBeAWebAddress() {
		String json = draftJson("Planting test", "Test source").replace("https://example.org/test",
				"javascript:alert(1)");

		MvcTestResult result = send("POST", ADMIN_PATH, json, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("sourceUrl");
	}

	@Test
	void listsArticlesByStatus() {
		create(draftJson("A draft", "Test source"));
		long inReview = create(draftJson("In review", "Test source"));
		action(inReview, "submit", null);

		MvcTestResult queue = send("GET", ADMIN_PATH + "?status=IN_REVIEW", null, "ADMIN");
		MvcTestResult all = send("GET", ADMIN_PATH, null, "ADMIN");

		assertThat(queue).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
		assertThat(queue).bodyJson().extractingPath("$.items[0].title").isEqualTo("In review");
		assertThat(all).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
		// A list shows titles only
		assertThat(all).bodyJson().doesNotHavePath("$.items[0].body");
	}

	@Test
	void formOptionsOfferEveryCropAndDistrict() {
		MvcTestResult result = send("GET", ADMIN_PATH + "/form-options", null, "ADMIN");

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.crops[0].nameEn").isEqualTo("Beans");
		assertThat(result).bodyJson().extractingPath("$.districts.length()").isEqualTo(25);
		assertThat(result).bodyJson()
			.extractingPath("$.officerTopics")
			.isEqualTo(List.of("PEST_DISEASE", "SAFE_HANDLING"));
	}

	@Test
	void anArticleIsTaggedWithTheDistrictsItIsFor() {
		String json = draftJson("Hill country", "Test source").replace("\"language\"",
				"\"districtIds\":[5,4,5],\"language\"");

		MvcTestResult created = send("POST", ADMIN_PATH, json, "ADMIN");

		// Once each, in order
		assertThat(created).hasStatus(HttpStatus.CREATED)
			.bodyJson()
			.extractingPath("$.districtIds")
			.isEqualTo(List.of(4, 5));
		long id = ((Number) JsonPath.read(body(created), "$.id")).longValue();
		action(id, "submit", null);
		action(id, "publish", null);
		assertThat(send("GET", PUBLIC_PATH + "?districtId=4", null, "FARMER")).bodyJson()
			.extractingPath("$.items[0].title")
			.isEqualTo("Hill country");
	}

	@Test
	void anUnknownDistrictIs400OnTheDistrictsField() {
		String json = draftJson("Planting test", "Test source").replace("\"language\"",
				"\"districtIds\":[99],\"language\"");

		MvcTestResult result = send("POST", ADMIN_PATH, json, "ADMIN");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("districtIds");
	}

	@Test
	void changingOnlyTheDistrictsIsACorrection() {
		long id = publishedArticle();
		String json = correctionJson("Planting test", "Only for Kandy.").replace("\"reason\"",
				"\"districtIds\":[4],\"reason\"");

		MvcTestResult result = action(id, "correct", json);

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.districtIds").isEqualTo(List.of(4));
		assertThat(send("GET", PUBLIC_PATH + "/" + id, null, "FARMER")).bodyJson()
			.extractingPath("$.districts[0].nameEn")
			.isEqualTo("Kandy");
	}

	@Test
	void theContactOfficerTickIsKeptThroughReviewAndShownToFarmers() {
		long id = create(ticked(draftJson("Planting test", "Test source")));
		action(id, "submit", null);
		action(id, "publish", null);

		assertThat(get(id)).bodyJson().extractingPath("$.officerAdvised").isEqualTo(true);
		assertThat(send("GET", PUBLIC_PATH + "/" + id, null, "FARMER")).bodyJson()
			.extractingPath("$.contactOfficer")
			.isEqualTo(true);
	}

	@Test
	void aDraftCanBeTickedAndUntickedAgain() {
		String draft = draftJson("Planting test", "Test source");
		long id = create(draft);

		assertThat(send("PUT", ADMIN_PATH + "/" + id, ticked(draft), "ADMIN")).bodyJson()
			.extractingPath("$.officerAdvised")
			.isEqualTo(true);
		assertThat(send("PUT", ADMIN_PATH + "/" + id, draft, "ADMIN")).bodyJson()
			.extractingPath("$.officerAdvised")
			.isEqualTo(false);
	}

	@Test
	void leavingOutTheContactOfficerChoiceIs400SoAdviceIsNeverLostBySilence() {
		long id = publishedArticle();
		String draft = draftJson("Planting test", "Test source").replace(",\"officerAdvised\":false", "");
		String correction = correctionJson("Corrected", "Fixed a typo.").replace("\"officerAdvised\":false,", "");

		for (MvcTestResult result : List.of(send("POST", ADMIN_PATH, draft, "ADMIN"),
				action(id, "correct", correction))) {
			assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson()
				.extractingPath("$.errors[0].field")
				.isEqualTo("officerAdvised");
		}
	}

	@Test
	void changingOnlyTheContactOfficerTickIsAnAuditedCorrection() {
		long id = publishedArticle();
		Logger audit = (Logger) LoggerFactory.getLogger("audit.guidance");
		ListAppender<ILoggingEvent> events = new ListAppender<>();
		events.start();
		audit.addAppender(events);
		try {
			MvcTestResult result = action(id, "correct",
					ticked(correctionJson("Planting test", "Farmers should ask an officer.")));

			assertThat(result).hasStatusOk().bodyJson().extractingPath("$.officerAdvised").isEqualTo(true);
		}
		finally {
			audit.detachAppender(events);
		}
		assertThat(events.list).singleElement()
			.satisfies((event) -> assertThat(event.getKeyValuePairs().toString()).contains("officerAdvised=false",
					"officerAdvised=true", "Farmers should ask an officer."));
	}

	@Test
	void anUnknownArticleIsNotFound() {
		assertThat(send("GET", ADMIN_PATH + "/999999", null, "ADMIN")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(action(999999, "publish", null)).hasStatus(HttpStatus.NOT_FOUND);
	}

	/** A published article made through the review steps. */
	private long publishedArticle() {
		long id = create(draftJson("Planting test", "Test source"));
		action(id, "submit", null);
		assertThat(action(id, "publish", null)).hasStatusOk();
		return id;
	}

	private String draftJson(String title, String sourceName) {
		return """
				{"articleType":"GUIDE","cropId":%d,"cropStage":"PLANTING","topic":"PLANTING","language":"EN",
				 "title":"%s","body":"Test step 1.\\nTest step 2.","sourceName":%s,
				 "sourceUrl":"https://example.org/test","sourcePublishedOn":"2026-10-01","officerAdvised":false}
				""".formatted(this.beans, title, (sourceName != null) ? "\"" + sourceName + "\"" : "null");
	}

	private String correctionJson(String title, String reason) {
		return """
				{"articleType":"GUIDE","cropId":%d,"cropStage":"PLANTING","topic":"PLANTING",
				 "title":"%s","body":"Test step 1.\\nTest step 2.","sourceName":"Test source",
				 "sourceUrl":"https://example.org/test","sourcePublishedOn":"2026-10-01",
				 "officerAdvised":false,"reason":"%s"}
				""".formatted(this.beans, title, reason);
	}

	/** The same request with "contact an officer" ticked (ATC-044). */
	private static String ticked(String json) {
		return json.replace("\"officerAdvised\":false", "\"officerAdvised\":true");
	}

	private static String reason(String reason) {
		return "{\"reason\":\"" + reason + "\"}";
	}

	private long create(String json) {
		MvcTestResult result = send("POST", ADMIN_PATH, json, "ADMIN");
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return ((Number) JsonPath.read(body(result), "$.id")).longValue();
	}

	private MvcTestResult get(long id) {
		return send("GET", ADMIN_PATH + "/" + id, null, "ADMIN");
	}

	private String status(long id) {
		return this.jdbc.queryForObject("select status from guidance_articles where id = ?", String.class, id);
	}

	private MvcTestResult action(long id, String action, String json) {
		return send("POST", ADMIN_PATH + "/" + id + "/" + action, json, "ADMIN");
	}

	private MvcTestResult send(String method, String uri, String json, String role) {
		String token = this.issuer.issue(ADMIN_ID, Set.of(role)).value();
		var request = switch (method) {
			case "GET" -> this.mvc.get();
			case "POST" -> this.mvc.post();
			case "PUT" -> this.mvc.put();
			default -> throw new IllegalArgumentException(method);
		};
		var spec = request.uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		if (json != null) {
			spec = spec.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return spec.exchange();
	}

	private static String body(MvcTestResult result) {
		try {
			return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
