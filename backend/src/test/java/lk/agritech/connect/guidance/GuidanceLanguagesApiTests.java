package lk.agritech.connect.guidance;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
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
 * Guidance in Sinhala and English (ATC-046) from the outside: adding a language version,
 * the tags the versions share, and the check of Sinhala safety wording. Made-up crops and
 * test text only, never real advice (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
class GuidanceLanguagesApiTests {

	private static final String ADMIN_PATH = "/api/admin/guidance/articles";

	private static final String PUBLIC_PATH = "/api/guidance/articles";

	private static final String SINHALA = """
			{"language":"SI","title":" Sinhala title ","body":"Sinhala step 1."}
			""";

	private static final String CHECKED = "{\"safetyWordingChecked\":true}";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private GuidanceTestData data;

	private int beans;

	private UUID group;

	/** A real user, because safety_checked_by points to users */
	private long adminId;

	@BeforeEach
	void createTestData() {
		this.data = new GuidanceTestData(this.jdbc);
		this.data.deleteAll();
		this.beans = this.data.crop("Beans", null);
		this.group = GuidanceTestData.group();
		this.adminId = this.data.admin();
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void aTranslationCopiesTagsAndSourceAndIsPublishedLikeAnyDraft() {
		long english = published("EN", "PLANTING");
		this.data.tagDistricts(english, 4, 5);
		this.data.deactivateCrop(this.beans);

		MvcTestResult created = post(english, "translations", SINHALA);

		assertThat(created).hasStatus(HttpStatus.CREATED);
		assertThat(created).bodyJson().extractingPath("$.status").isEqualTo("DRAFT");
		assertThat(created).bodyJson().extractingPath("$.title").isEqualTo("Sinhala title");
		assertThat(created).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Beans");
		assertThat(created).bodyJson().extractingPath("$.topic").isEqualTo("PLANTING");
		assertThat(created).bodyJson().extractingPath("$.districtIds").isEqualTo(List.of(4, 5));
		assertThat(created).bodyJson().extractingPath("$.sourceName").isEqualTo(GuidanceTestData.SOURCE);
		assertThat(created).bodyJson().extractingPath("$.authorId").isEqualTo((int) this.adminId);
		assertThat(created).bodyJson().extractingPath("$.versions[*].language").isEqualTo(List.of("EN", "SI"));
		assertThat(created).bodyJson().extractingPath("$.versions[*].status").isEqualTo(List.of("PUBLISHED", "DRAFT"));
		assertThat(created).bodyJson().extractingPath("$.safetyCheckNeeded").isEqualTo(false);
		assertThat(farmerTitles()).containsExactly("EN title");

		long sinhala = id(created);
		assertThat(post(sinhala, "submit", null)).hasStatusOk();
		assertThat(farmerTitles()).containsExactly("EN title");
		assertThat(post(sinhala, "publish", null)).hasStatusOk();

		// One article for the farmer, now in Sinhala
		assertThat(farmerTitles()).containsExactly("Sinhala title");
	}

	@Test
	void aTranslationNeedsALanguageTitleAndText() {
		long english = published("EN", "PLANTING");

		MvcTestResult result = post(english, "translations", "{\"title\":\" \"}");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.containsExactlyInAnyOrder("language", "title", "body");
	}

	@Test
	void onlyAdministratorsTranslate() {
		long english = published("EN", "PLANTING");
		String uri = ADMIN_PATH + "/" + english + "/translations";

		assertThat(this.mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(SINHALA).exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
		for (String role : List.of("FARMER", "OFFICER", "BUYER")) {
			assertThat(send(HttpMethod.POST, uri, SINHALA, role)).hasStatus(HttpStatus.FORBIDDEN);
		}
		assertThat(post(999999, "translations", SINHALA)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void eachLanguageIsThereOnceUntilItIsArchived() {
		long english = published("EN", "PLANTING");
		long sinhala = id(post(english, "translations", SINHALA));

		assertThat(post(english, "translations", SINHALA)).hasStatus(HttpStatus.CONFLICT);
		// The draft cannot become a second English version either
		assertThat(put(sinhala, draftJson("EN", "PLANTING", "Changed"))).hasStatus(HttpStatus.CONFLICT);

		post(sinhala, "submit", null);
		post(sinhala, "publish", null);
		assertThat(post(sinhala, "archive", "{\"reason\":\"Wrong.\"}")).hasStatusOk();
		assertThat(post(sinhala, "translations", SINHALA.replace("SI", "TA"))).hasStatus(HttpStatus.CONFLICT);
		assertThat(post(english, "translations", SINHALA)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void twoAdministratorsTranslatingAtOnceMakeOneVersion() {
		long english = published("EN", "PLANTING");

		List<CompletableFuture<Integer>> both = Stream.of(1, 2)
			.map((admin) -> CompletableFuture
				.supplyAsync(() -> post(english, "translations", SINHALA).getResponse().getStatus()))
			.toList();

		assertThat(both.stream().map(CompletableFuture::join).toList()).containsExactlyInAnyOrder(201, 409);
	}

	@Test
	void changedTagsOfADraftChangeOnTheOtherDraft() {
		long english = this.data.article(this.group, "EN", "EN title", this.beans, "PLANTING", "PLANTING", "DRAFT");
		long sinhala = id(post(english, "translations", SINHALA));

		MvcTestResult result = put(sinhala,
				draftJson("SI", "HARVEST", "Changed").replace("\"districtIds\":[]", "\"districtIds\":[4]"));

		assertThat(result).hasStatusOk();
		MvcTestResult other = get(english);
		assertThat(other).bodyJson().extractingPath("$.topic").isEqualTo("HARVEST");
		assertThat(other).bodyJson().extractingPath("$.districtIds").isEqualTo(List.of(4));
		assertThat(other).bodyJson().extractingPath("$.title").isEqualTo("EN title");
	}

	@Test
	void aDraftNeverChangesThePublishedVersion() {
		long english = published("EN", "PLANTING");
		long sinhala = id(post(english, "translations", SINHALA));

		assertThat(put(sinhala, draftJson("SI", "HARVEST", "Changed"))).hasStatus(HttpStatus.CONFLICT);
		assertThat(get(english)).bodyJson().extractingPath("$.topic").isEqualTo("PLANTING");
		// Its own text can change
		assertThat(put(sinhala, draftJson("SI", "PLANTING", "Changed"))).hasStatusOk();
	}

	@Test
	void aCorrectionChangesTheTagsOfEveryVersionAndRecordsEachPublishedOne() {
		long english = published("EN", "PLANTING");
		long sinhala = published("SI", "PLANTING");
		long tamil = this.data.article(this.group, "TA", "TA title", this.beans, "PLANTING", "PLANTING", "DRAFT");

		assertThat(post(english, "correct", correctionJson("HARVEST", "EN title", false))).hasStatusOk();

		for (long id : List.of(english, sinhala, tamil)) {
			assertThat(get(id)).bodyJson().extractingPath("$.topic").isEqualTo("HARVEST");
		}
		assertThat(get(sinhala)).bodyJson().extractingPath("$.title").isEqualTo("SI title");
		assertThat(correctors(english)).containsExactly(this.adminId);
		assertThat(correctors(sinhala)).containsExactly(this.adminId);
		assertThat(correctors(tamil)).isEmpty();
	}

	@Test
	void aCorrectionOfOnlyTheTextLeavesTheOtherVersionAlone() {
		long english = published("EN", "PLANTING");
		long sinhala = published("SI", "PLANTING");

		assertThat(post(english, "correct", correctionJson("PLANTING", "Typo fixed", false))).hasStatusOk();

		assertThat(send(HttpMethod.GET, PUBLIC_PATH + "/" + sinhala, null, "FARMER")).bodyJson()
			.extractingPath("$.updatedAt")
			.isNull();
		assertThat(correctors(english)).containsExactly(this.adminId);
		assertThat(correctors(sinhala)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "{}", "{\"safetyWordingChecked\":false}" })
	void sinhalaSafetyWordingIsNotPublishedUnchecked(String json) {
		long sinhala = inReview("SI", "PEST_DISEASE");

		MvcTestResult result = post(sinhala, "publish", json.isEmpty() ? null : json);

		assertNeedsCheck(result);
		assertThat(get(sinhala)).bodyJson().extractingPath("$.status").isEqualTo("IN_REVIEW");
		assertThat(get(sinhala)).bodyJson().extractingPath("$.safetyCheckNeeded").isEqualTo(true);
	}

	@Test
	void publishingKeepsWhoConfirmedTheWordingAndWhen() {
		long sinhala = inReview("SI", "PEST_DISEASE");

		MvcTestResult result = post(sinhala, "publish", CHECKED);

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.safetyCheckedBy").isEqualTo((int) this.adminId);
		assertThat(result).bodyJson().extractingPath("$.safetyCheckedAt").isNotNull();
	}

	@Test
	void englishSafetyArticlesNeedNoSinhalaCheck() {
		MvcTestResult result = post(inReview("EN", "PEST_DISEASE"), "publish", null);

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.safetyCheckedBy").isNull();
	}

	@Test
	void newSinhalaSafetyWordingIsCheckedAgain() {
		long sinhala = inReview("SI", "PEST_DISEASE");
		post(sinhala, "publish", CHECKED);

		assertNeedsCheck(post(sinhala, "correct", correctionJson("PEST_DISEASE", "New words", false)));
		assertThat(get(sinhala)).bodyJson().extractingPath("$.title").isEqualTo("SI title");
		assertThat(post(sinhala, "correct", correctionJson("PEST_DISEASE", "New words", true))).hasStatusOk();
		// The words stay the same, so the check still holds
		assertThat(post(sinhala, "correct", correctionJson("SAFE_HANDLING", "New words", false))).hasStatusOk()
			.bodyJson()
			.extractingPath("$.safetyCheckedBy")
			.isEqualTo((int) this.adminId);
	}

	@Test
	void anOldCheckDoesNotCoverWordsChangedLater() {
		long sinhala = inReview("SI", "PEST_DISEASE");
		post(sinhala, "publish", CHECKED);

		assertThat(post(sinhala, "correct", correctionJson("PLANTING", "New words", false))).hasStatusOk()
			.bodyJson()
			.extractingPath("$.safetyCheckedBy")
			.isNull();
		assertNeedsCheck(post(sinhala, "correct", correctionJson("PEST_DISEASE", "New words", false)));
	}

	@Test
	void anEnglishCorrectionThatMakesTheSinhalaASafetyArticleNeedsTheCheck() {
		long english = published("EN", "PLANTING");
		long sinhala = published("SI", "PLANTING");

		assertNeedsCheck(post(english, "correct", correctionJson("PEST_DISEASE", "EN title", false)));
		assertThat(get(sinhala)).bodyJson().extractingPath("$.topic").isEqualTo("PLANTING");

		assertThat(post(english, "correct", correctionJson("PEST_DISEASE", "EN title", true))).hasStatusOk()
			.bodyJson()
			.extractingPath("$.safetyCheckedBy")
			.isNull();
		assertThat(get(sinhala)).bodyJson().extractingPath("$.safetyCheckedBy").isEqualTo((int) this.adminId);
	}

	private static void assertNeedsCheck(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("safetyWordingChecked");
	}

	/** A published version of this test's article. */
	private long published(String language, String topic) {
		return this.data.published(this.group, language, language + " title", this.beans, "PLANTING", topic);
	}

	private long inReview(String language, String topic) {
		long id = this.data.article(this.group, language, language + " title", this.beans, "PLANTING", topic,
				"IN_REVIEW");
		this.jdbc.update("update guidance_articles set source_name = ? where id = ?", GuidanceTestData.SOURCE, id);
		return id;
	}

	private String draftJson(String language, String topic, String title) {
		return """
				{"articleType":"GUIDE","cropId":%d,"cropStage":"PLANTING","topic":"%s","language":"%s",
				 "title":"%s","body":"Test step 1.","sourceName":"Test source","districtIds":[],
				 "officerAdvised":false}
				""".formatted(this.beans, topic, language, title);
	}

	private String correctionJson(String topic, String title, boolean checked) {
		return """
				{"articleType":"GUIDE","cropId":%d,"cropStage":"PLANTING","topic":"%s","title":"%s",
				 "body":"Test step 1.\\nTest step 2.","sourceName":"Test source","officerAdvised":false,
				 "reason":"Test reason.","safetyWordingChecked":%s}
				""".formatted(this.beans, topic, title, checked);
	}

	private List<String> farmerTitles() {
		return JsonPath.read(body(send(HttpMethod.GET, PUBLIC_PATH + "?language=SI", null, "FARMER")),
				"$.items[*].title");
	}

	private MvcTestResult get(long id) {
		return send(HttpMethod.GET, ADMIN_PATH + "/" + id, null, "ADMIN");
	}

	private MvcTestResult put(long id, String json) {
		return send(HttpMethod.PUT, ADMIN_PATH + "/" + id, json, "ADMIN");
	}

	private MvcTestResult post(long id, String action, String json) {
		return send(HttpMethod.POST, ADMIN_PATH + "/" + id + "/" + action, json, "ADMIN");
	}

	private MvcTestResult send(HttpMethod method, String uri, String json, String role) {
		String token = this.issuer.issue(this.adminId, Set.of(role)).value();
		var request = this.mvc.method(method).uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		if (json != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return request.exchange();
	}

	private static long id(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return ((Number) JsonPath.read(body(result), "$.id")).longValue();
	}

	private static String body(MvcTestResult result) {
		try {
			return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/** Who corrected this article after it was published, from the audit history. */
	private List<Long> correctors(long articleId) {
		return new AuditTestRows(this.jdbc).of("guidance_articles", articleId)
			.stream()
			.filter((row) -> row.action().equals("GUIDANCE_CORRECTED"))
			.map(AuditTestRows.Row::actorId)
			.toList();
	}

}
