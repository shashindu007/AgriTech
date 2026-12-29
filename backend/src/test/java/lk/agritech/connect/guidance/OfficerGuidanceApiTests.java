package lk.agritech.connect.guidance;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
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
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Officers draft local advice (ATC-041): "A verified officer can create a draft and tag
 * the crop or district where relevant. A draft is not public until approved."
 * <p>
 * Made-up people, crops and test text only, never real advice (docs/rules/README.md).
 */
@IntegrationTest
@AutoConfigureMockMvc
class OfficerGuidanceApiTests {

	private static final String MINE = "/api/guidance/articles/mine";

	private static final String PUBLIC = "/api/guidance/articles";

	private static final String ADMIN = "/api/admin/guidance/articles";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private GuidanceTestData data;

	private int beans;

	private long officer;

	private long otherOfficer;

	private long admin;

	@BeforeEach
	void createTestData() {
		this.data = new GuidanceTestData(this.jdbc);
		this.data.deleteAll();
		this.beans = this.data.crop("Beans", "බෝංචි");
		this.officer = this.data.officer("Test Officer One");
		this.otherOfficer = this.data.officer("Test Officer Two");
		this.admin = this.data.admin();
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void adviceIsPublicOnlyAfterAnAdministratorApprovesIt() {
		long id = draft();
		MvcTestResult saved = asOfficer(HttpMethod.GET, "/" + id, null);
		assertThat(saved).hasStatusOk().bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Beans");
		assertThat(saved).bodyJson().extractingPath("$.districtIds[0]").isEqualTo(4);
		assertThat(readByFarmer(id)).hasStatus(HttpStatus.NOT_FOUND);

		assertThat(asOfficer(HttpMethod.POST, "/" + id + "/submit", null)).hasStatusOk()
			.bodyJson()
			.extractingPath("$.status")
			.isEqualTo("IN_REVIEW");
		assertThat(readByFarmer(id)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(asAdmin(HttpMethod.GET, "/" + id, null)).bodyJson()
			.extractingPath("$.authorName")
			.isEqualTo("Test Officer One");

		assertThat(asAdmin(HttpMethod.POST, "/" + id + "/publish", null)).hasStatusOk();

		assertThat(readByFarmer(id)).hasStatusOk();
		assertThat(news(this.officer)).isEqualTo(1);
	}

	@Test
	void adviceOfAnotherOfficerIsNotFound() {
		long id = draft();

		assertThat(send(HttpMethod.GET, MINE + "/" + id, null, this.otherOfficer, "OFFICER"))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.PUT, MINE + "/" + id, json("Changed"), this.otherOfficer, "OFFICER"))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.POST, MINE + "/" + id + "/submit", null, this.otherOfficer, "OFFICER"))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.GET, MINE, null, this.otherOfficer, "OFFICER")).bodyJson()
			.extractingPath("$.totalItems")
			.isEqualTo(0);
		assertThat(asOfficer(HttpMethod.GET, "", null)).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
	}

	@Test
	void adviceCannotBeChangedWhileItIsReviewed() {
		long id = draft();
		asOfficer(HttpMethod.POST, "/" + id + "/submit", null);

		assertThat(asOfficer(HttpMethod.PUT, "/" + id, json("Changed"))).hasStatus(HttpStatus.CONFLICT);
		assertThat(asOfficer(HttpMethod.POST, "/" + id + "/submit", null)).hasStatus(HttpStatus.CONFLICT);
		assertThat(asOfficer(HttpMethod.GET, "/" + id, null)).bodyJson()
			.extractingPath("$.title")
			.isEqualTo("Test advice");
	}

	@Test
	void theTagsAreFixedOnceAnAdministratorAddedAnotherLanguage() {
		long id = draft();
		long translation = idOf(asAdmin(HttpMethod.POST, "/" + id + "/translations",
				"{\"language\":\"SI\",\"title\":\"Test title\",\"body\":\"Test step.\"}"));

		assertThat(asOfficer(HttpMethod.PUT, "/" + id, json("Changed").replace("[4]", "[5]")))
			.hasStatus(HttpStatus.CONFLICT);
		assertThat(asAdmin(HttpMethod.GET, "/" + translation, null)).bodyJson()
			.extractingPath("$.districtIds[0]")
			.isEqualTo(4);
		assertThat(asOfficer(HttpMethod.PUT, "/" + id, json("Changed"))).hasStatusOk();
	}

	@Test
	void theOfficerHearsEveryTimeTheAdviceIsSentBack() {
		long id = draft();
		for (int time = 1; time <= 2; time++) {
			asOfficer(HttpMethod.POST, "/" + id + "/submit", null);
			assertThat(asAdmin(HttpMethod.POST, "/" + id + "/send-back", "{\"reason\":\"Add the area.\"}"))
				.hasStatusOk();
			assertThat(news(this.officer)).isEqualTo(time);
		}

		MvcTestResult sentBack = asOfficer(HttpMethod.GET, "/" + id, null);
		assertThat(sentBack).bodyJson().extractingPath("$.reviewNote").isEqualTo("Add the area.");
		assertThat(asOfficer(HttpMethod.PUT, "/" + id, json("Changed"))).hasStatusOk();
	}

	@Test
	void anAdministratorGetsNoNotificationAboutTheirOwnArticle() {
		long id = idOf(asAdmin(HttpMethod.POST, "", json("Test guide")));
		asAdmin(HttpMethod.POST, "/" + id + "/submit", null);

		assertThat(asAdmin(HttpMethod.POST, "/" + id + "/publish", null)).hasStatusOk();

		assertThat(news(this.admin)).isZero();
	}

	private long draft() {
		return idOf(asOfficer(HttpMethod.POST, "", json("Test advice")));
	}

	private String json(String title) {
		return """
				{"articleType":"ADVISORY","cropId":%d,"cropStage":"GROWING","topic":"IRRIGATION","language":"EN",
				 "title":"%s","body":"Test step 1.\\nTest step 2.","sourceName":"Test source",
				 "districtIds":[4],"officerAdvised":false}
				""".formatted(this.beans, title);
	}

	private long news(long userId) {
		return this.jdbc.queryForObject(
				"select count(*) from notifications where user_id = ? and type = 'GUIDANCE_REVIEW'", Long.class,
				userId);
	}

	private MvcTestResult readByFarmer(long id) {
		return send(HttpMethod.GET, PUBLIC + "/" + id, null, this.otherOfficer, "FARMER");
	}

	private MvcTestResult asOfficer(HttpMethod method, String path, String json) {
		return send(method, MINE + path, json, this.officer, "OFFICER");
	}

	private MvcTestResult asAdmin(HttpMethod method, String path, String json) {
		return send(method, ADMIN + path, json, this.admin, "ADMIN");
	}

	private MvcTestResult send(HttpMethod method, String uri, String json, long userId, String role) {
		var request = this.mvc.method(method)
			.uri(uri)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(userId, Set.of(role)).value());
		if (json != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return request.exchange();
	}

	private static long idOf(MvcTestResult created) {
		assertThat(created).hasStatus(HttpStatus.CREATED);
		try {
			String body = created.getResponse().getContentAsString(StandardCharsets.UTF_8);
			return ((Number) JsonPath.read(body, "$.id")).longValue();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
