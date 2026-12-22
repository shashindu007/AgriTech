package lk.agritech.connect.guidance;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Browsing published guidance (ATC-039) from the outside: real tokens, the whole security
 * filter chain and a real database. Made-up crops and test text only, never real advice
 * (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
class GuidanceApiTests {

	private static final String PATH = "/api/guidance/articles";

	/** Fixed district IDs from the districts migration. */
	private static final int KANDY = 4;

	private static final int MATALE = 5;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private GuidanceTestData data;

	private int beans;

	private int carrot;

	@BeforeEach
	void createTestData() {
		this.data = new GuidanceTestData(this.jdbc);
		this.data.deleteAll();
		this.beans = this.data.crop("Beans", "බෝංචි");
		this.carrot = this.data.crop("Carrot", null);
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void noTokenIs401() {
		MvcTestResult result = this.mvc.get().uri(PATH).exchange();

		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void buyersDoNotBrowseFarmingGuidance() {
		assertThat(get(PATH, "BUYER")).hasStatus(HttpStatus.FORBIDDEN);
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "OFFICER", "ADMIN" })
	void farmersOfficersAndAdminsMayRead(String role) {
		assertThat(get(PATH, role)).hasStatus(HttpStatus.OK);
	}

	@Test
	void showsOnlyPublishedGuidance() {
		this.data.published(GuidanceTestData.group(), "EN", "Published", this.beans, null, "PLANTING");
		for (String status : new String[] { "DRAFT", "IN_REVIEW", "ARCHIVED" }) {
			this.data.article(GuidanceTestData.group(), "EN", status, this.beans, null, "PLANTING", status);
		}

		MvcTestResult result = get(PATH + "?language=EN", "FARMER");

		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.items[0].title").isEqualTo("Published");
	}

	@Test
	void showsTheSourceAndDateOfEachArticle() {
		this.data.published(GuidanceTestData.group(), "EN", "Planting beans", this.beans, "PLANTING", "PLANTING");

		MvcTestResult result = get(PATH + "?language=EN", "FARMER");

		assertThat(result).bodyJson().extractingPath("$.items[0].source.name").isEqualTo(GuidanceTestData.SOURCE);
		assertThat(result).bodyJson().extractingPath("$.items[0].source.url").isEqualTo("https://example.org/test");
		assertThat(result).bodyJson().extractingPath("$.items[0].source.publishedOn").isEqualTo("2026-10-01");
		assertThat(result).bodyJson().extractingPath("$.items[0].publishedAt").isNotNull();
		assertThat(result).bodyJson().extractingPath("$.items[0].crop.nameEn").isEqualTo("Beans");
		assertThat(result).bodyJson().extractingPath("$.items[0].cropStage").isEqualTo("PLANTING");
		// A list shows titles only; the text comes with one article
		assertThat(result).bodyJson().doesNotHavePath("$.items[0].body");
	}

	@Test
	void aNewlyPublishedArticleHasNoUpdateDate() {
		long id = this.data.published(GuidanceTestData.group(), "EN", "Not changed", null, null, "PLANTING");

		assertThat(get(PATH + "?language=EN", "FARMER")).bodyJson().extractingPath("$.items[0].updatedAt").isNull();
		assertThat(get(PATH + "/" + id, "FARMER")).bodyJson().extractingPath("$.updatedAt").isNull();
	}

	@Test
	void anArticleCorrectedAfterPublishingShowsWhenItWasUpdated() {
		long id = this.data.published(GuidanceTestData.group(), "EN", "Corrected", null, null, "PLANTING");
		this.data.correctedAt(id, "2026-11-20T10:30:00+05:30");

		MvcTestResult list = get(PATH + "?language=EN", "FARMER");
		MvcTestResult one = get(PATH + "/" + id, "FARMER");

		assertThat(list).bodyJson().extractingPath("$.items[0].updatedAt").isEqualTo("2026-11-20T05:00:00Z");
		assertThat(one).bodyJson().extractingPath("$.updatedAt").isEqualTo("2026-11-20T05:00:00Z");
		// The first publish date is kept (ATC-042)
		assertThat(one).bodyJson().extractingPath("$.publishedAt").isEqualTo("2026-11-01T02:30:00Z");
	}

	@Test
	void filtersByCropStageAndTopic() {
		this.data.published(GuidanceTestData.group(), "EN", "Beans planting", this.beans, "PLANTING", "PLANTING");
		this.data.published(GuidanceTestData.group(), "EN", "Beans harvest", this.beans, "HARVESTING", "HARVEST");
		this.data.published(GuidanceTestData.group(), "EN", "Carrot planting", this.carrot, "PLANTING", "PLANTING");
		this.data.published(GuidanceTestData.group(), "EN", "Any crop irrigation", null, null, "IRRIGATION");

		assertThat(titles("cropId=" + this.beans)).containsExactly("Beans planting", "Beans harvest");
		assertThat(titles("stage=PLANTING")).containsExactly("Beans planting", "Carrot planting");
		assertThat(titles("topic=IRRIGATION")).containsExactly("Any crop irrigation");
		assertThat(titles("cropId=" + this.beans + "&topic=HARVEST")).containsExactly("Beans harvest");
	}

	@Test
	void aCropFilterDoesNotClaimGeneralAdviceIsForThatCrop() {
		this.data.published(GuidanceTestData.group(), "EN", "Any crop irrigation", null, null, "IRRIGATION");

		assertThat(titles("cropId=" + this.beans)).isEmpty();
	}

	@Test
	void aDistrictFilterShowsOnlyAdviceTaggedForThatDistrict() {
		long kandy = this.data.published(GuidanceTestData.group(), "EN", "Kandy advice", null, null, "PLANTING");
		this.data.tagDistricts(kandy, KANDY);
		long matale = this.data.published(GuidanceTestData.group(), "EN", "Matale advice", null, null, "PLANTING");
		this.data.tagDistricts(matale, MATALE);
		this.data.published(GuidanceTestData.group(), "EN", "Any area advice", null, null, "PLANTING");

		assertThat(titles("districtId=" + KANDY)).containsExactly("Kandy advice");
		// Advice for every area is never claimed to be for one district (ATC-043)
		assertThat(titles("districtId=" + KANDY)).doesNotContain("Any area advice");
		assertThat(titles("")).hasSize(3);
	}

	@Test
	void showsTheDistrictTagsOfEachArticle() {
		long id = this.data.published(GuidanceTestData.group(), "EN", "Hill country", null, null, "PLANTING");
		this.data.tagDistricts(id, MATALE, KANDY);
		this.data.published(GuidanceTestData.group(), "EN", "No area", null, null, "HARVEST");

		MvcTestResult list = get(PATH + "?language=EN", "FARMER");
		MvcTestResult one = get(PATH + "/" + id, "FARMER");

		// In the official order of districts
		assertThat(list).bodyJson()
			.extractingPath("$.items[0].districts[*].nameEn")
			.isEqualTo(List.of("Kandy", "Matale"));
		assertThat(list).bodyJson().extractingPath("$.items[1].districts").isEqualTo(List.of());
		assertThat(one).bodyJson().extractingPath("$.districts[0].nameSi").isEqualTo("මහනුවර");
	}

	@Test
	void highRiskArticlesAndTickedOnesTellTheFarmerToContactAnOfficer() {
		long plain = this.data.published(GuidanceTestData.group(), "EN", "Plain", null, null, "PLANTING");
		long ticked = this.data.published(GuidanceTestData.group(), "EN", "Ticked", null, null, "FERTILIZER");
		this.data.adviseOfficer(ticked);
		// Nobody ticked it: the topic alone is enough (ATC-044)
		long pest = this.data.published(GuidanceTestData.group(), "EN", "Pest", null, null, "PEST_DISEASE");

		assertThat(get(PATH + "?language=EN", "FARMER")).bodyJson()
			.extractingPath("$.items[*].contactOfficer")
			.isEqualTo(List.of(false, true, true));
		assertThat(get(PATH + "/" + plain, "FARMER")).bodyJson().extractingPath("$.contactOfficer").isEqualTo(false);
		assertThat(get(PATH + "/" + ticked, "FARMER")).bodyJson().extractingPath("$.contactOfficer").isEqualTo(true);
		assertThat(get(PATH + "/" + pest, "FARMER")).bodyJson().extractingPath("$.contactOfficer").isEqualTo(true);
	}

	@Test
	void filterOptionsOfferOnlyDistrictsWithPublishedGuidance() {
		long published = this.data.published(GuidanceTestData.group(), "EN", "Published", null, null, "PLANTING");
		this.data.tagDistricts(published, KANDY);
		long draft = this.data.article(GuidanceTestData.group(), "EN", "Draft", null, null, "PLANTING", "DRAFT");
		this.data.tagDistricts(draft, MATALE);

		MvcTestResult result = get(PATH + "/filter-options", "FARMER");

		assertThat(result).bodyJson().extractingPath("$.districts[*].id").isEqualTo(List.of(KANDY));
	}

	@Test
	void listsTopicsInTheOrderOfFarmWork() {
		this.data.published(GuidanceTestData.group(), "EN", "Harvest", null, null, "HARVEST");
		this.data.published(GuidanceTestData.group(), "EN", "Fertilizer", null, null, "FERTILIZER");
		this.data.published(GuidanceTestData.group(), "EN", "Land", null, null, "LAND_PREP");

		assertThat(titles("")).containsExactly("Land", "Fertilizer", "Harvest");
	}

	@Test
	void showsEachArticleOnceInTheReadersLanguage() {
		UUID both = GuidanceTestData.group();
		this.data.published(both, "EN", "Planting (English)", this.beans, null, "PLANTING");
		this.data.published(both, "SI", "Planting (Sinhala)", this.beans, null, "PLANTING");
		this.data.published(GuidanceTestData.group(), "EN", "Watering (English only)", this.beans, null, "IRRIGATION");

		assertThat(titles("language=SI")).containsExactly("Planting (Sinhala)", "Watering (English only)");
		assertThat(titles("language=EN")).containsExactly("Planting (English)", "Watering (English only)");
		// The page counts articles, not language versions
		assertThat(get(PATH + "?language=SI", "FARMER")).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
	}

	@Test
	void anArticleNotTranslatedYetSaysWhichLanguageItIsIn() {
		this.data.published(GuidanceTestData.group(), "EN", "English only", null, null, "PLANTING");

		MvcTestResult result = get(PATH + "?language=SI", "FARMER");

		assertThat(result).bodyJson().extractingPath("$.items[0].language").isEqualTo("EN");
	}

	@Test
	void theListSaysWhichLanguagesAreFinished() {
		UUID both = GuidanceTestData.group();
		this.data.published(both, "EN", "Land", null, null, "LAND_PREP");
		this.data.published(both, "SI", "Land (Sinhala)", null, null, "LAND_PREP");
		UUID unfinished = GuidanceTestData.group();
		this.data.published(unfinished, "EN", "Planting", null, null, "PLANTING");
		this.data.article(unfinished, "SI", "Planting (Sinhala draft)", null, null, "PLANTING", "IN_REVIEW");

		MvcTestResult result = get(PATH + "?language=SI", "FARMER");

		assertThat(result).bodyJson().extractingPath("$.items[0].languages").isEqualTo(List.of("EN", "SI"));
		assertThat(result).bodyJson().extractingPath("$.items[1].title").isEqualTo("Planting");
		assertThat(result).bodyJson().extractingPath("$.items[1].languages").isEqualTo(List.of("EN"));
	}

	@Test
	void pagesThroughTheList() {
		this.data.published(GuidanceTestData.group(), "EN", "Land", null, null, "LAND_PREP");
		this.data.published(GuidanceTestData.group(), "EN", "Planting", null, null, "PLANTING");
		this.data.published(GuidanceTestData.group(), "EN", "Harvest", null, null, "HARVEST");

		MvcTestResult result = get(PATH + "?language=EN&page=1&size=2", "FARMER");

		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$.items[0].title").isEqualTo("Harvest");
	}

	@Test
	void badFiltersAre400() {
		assertThat(get(PATH + "?topic=WEEDING", "FARMER")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get(PATH + "?cropId=0", "FARMER")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get(PATH + "?size=101", "FARMER")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void oneArticleHasItsTextAndLanguages() {
		UUID group = GuidanceTestData.group();
		long english = this.data.published(group, "EN", "Planting", this.beans, "PLANTING", "PLANTING");
		long sinhala = this.data.published(group, "SI", "Planting (Sinhala)", this.beans, "PLANTING", "PLANTING");
		this.data.article(group, "TA", "Planting (Tamil draft)", this.beans, "PLANTING", "PLANTING", "DRAFT");

		MvcTestResult result = get(PATH + "/" + english, "FARMER");

		assertThat(result).hasStatus(HttpStatus.OK);
		assertThat(result).bodyJson().extractingPath("$.body").isEqualTo("Test step 1.\nTest step 2.");
		assertThat(result).bodyJson().extractingPath("$.source.name").isEqualTo(GuidanceTestData.SOURCE);
		assertThat(result).bodyJson().extractingPath("$.crop.nameSi").isEqualTo("බෝංචි");
		// The Tamil draft is not published, so it is not offered
		assertThat(result).bodyJson().extractingPath("$.languages").asArray().containsExactly("EN", "SI");
		assertThat(result).bodyJson()
			.extractingPath("$.versions[*].id")
			.isEqualTo(List.of((int) english, (int) sinhala));
	}

	@Test
	void aDraftIsNotFound() {
		long draft = this.data.article(GuidanceTestData.group(), "EN", "Draft", null, null, "PLANTING", "DRAFT");

		MvcTestResult result = get(PATH + "/" + draft, "FARMER");

		assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("NOT_FOUND");
	}

	@Test
	void anUnknownArticleIsNotFound() {
		assertThat(get(PATH + "/999999", "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void filterOptionsOfferOnlyCropsWithPublishedGuidance() {
		this.data.published(GuidanceTestData.group(), "EN", "Beans planting", this.beans, null, "PLANTING");
		this.data.article(GuidanceTestData.group(), "EN", "Carrot draft", this.carrot, null, "PLANTING", "DRAFT");

		MvcTestResult result = get(PATH + "/filter-options", "FARMER");

		assertThat(result).hasStatus(HttpStatus.OK);
		assertThat(result).bodyJson().extractingPath("$.crops").asArray().hasSize(1);
		assertThat(result).bodyJson().extractingPath("$.crops[0].nameEn").isEqualTo("Beans");
	}

	/** The titles of the list, in order, for a query such as "topic=HARVEST". */
	private List<String> titles(String query) {
		try {
			String body = get(PATH + "?size=100&" + query, "FARMER").getResponse()
				.getContentAsString(StandardCharsets.UTF_8);
			return JsonPath.read(body, "$.items[*].title");
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private MvcTestResult get(String uri, String role) {
		String token = this.issuer.issue(2, Set.of(role)).value();
		return this.mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

}
