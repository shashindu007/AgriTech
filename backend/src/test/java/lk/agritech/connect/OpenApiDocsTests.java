package lk.agritech.connect;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Checks the OpenAPI description, and saves it to {@code target/openapi.json} so the
 * frontend can generate its API types from it without a running server (ADR-006). The
 * rules for it are in {@code docs/rules/api.md}.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiDocsTests {

	private static final Path SPEC_FILE = Path.of("target/openapi.json");

	/** Open, but says 401 itself when the browser sends no refresh cookie. */
	private static final String REFRESH = "/api/accounts/auth/refresh";

	@Autowired
	private MockMvcTester mvc;

	private JsonNode description;

	@BeforeEach
	void readDescription() throws Exception {
		MvcTestResult result = this.mvc.get().uri("/v3/api-docs").exchange();
		assertThat(result).hasStatusOk();
		String json = result.getResponse().getContentAsString();
		Files.writeString(SPEC_FILE, json);
		this.description = JsonMapper.shared().readTree(json);
	}

	@Test
	void servesOpenApiDescription() {
		assertThat(this.description.at("/info/title").asString()).isEqualTo("AgriTech Connect API");
		assertThat(endpoints()).isNotEmpty();
	}

	@Test
	void everyEndpointHasItsOwnSummary() {
		assertThat(endpoints()).allSatisfy(
				(endpoint) -> assertThat(endpoint.details().path("summary").asString("")).as(endpoint.toString())
					.isNotBlank());
		assertThat(endpoints()).extracting((endpoint) -> endpoint.details().path("summary").asString(""))
			.doesNotHaveDuplicates();
	}

	@Test
	void everyEndpointIsUnderItsModule() {
		List<String> modules = ApplicationModules.of(AgritechConnectApplication.class)
			.stream()
			.map((module) -> module.getIdentifier().toString())
			.toList();

		assertThat(endpoints())
			.allSatisfy((endpoint) -> assertThat(endpoint.details().path("tags")).as(endpoint.toString())
				.singleElement()
				.satisfies((tag) -> assertThat(modules).contains(tag.asString())));
	}

	@Test
	void everyEndpointShowsTheErrorFormat() {
		assertThat(this.description.at("/components/schemas/Problem/properties/code/enum")).isNotEmpty();
		assertThat(endpoints())
			.allSatisfy((endpoint) -> assertThat(endpoint.details().at("/responses/default/$ref").asString(""))
				.as(endpoint.toString())
				.isEqualTo("#/components/responses/Problem"));
	}

	@Test
	void saysWhichEndpointsNeedSignIn() {
		assertThat(endpoints()).filteredOn((endpoint) -> !endpoint.path().equals(REFRESH))
			.allSatisfy((endpoint) -> assertThat(answersSignInFirst(endpoint)).as(endpoint.toString())
				.isEqualTo(!endpoint.details().path("security").isEmpty()));
	}

	/** Asks the real endpoint without an access token. */
	private boolean answersSignInFirst(Endpoint endpoint) {
		MvcTestResult result = this.mvc.method(endpoint.method())
			.uri(endpoint.path().replaceAll("\\{\\w+}", "1"))
			.exchange();
		return result.getResponse().getStatus() == 401;
	}

	private List<Endpoint> endpoints() {
		List<Endpoint> endpoints = new ArrayList<>();
		this.description.path("paths")
			.properties()
			.forEach((path) -> path.getValue()
				.properties()
				.forEach((method) -> endpoints.add(new Endpoint(HttpMethod.valueOf(method.getKey().toUpperCase()),
						path.getKey(), method.getValue()))));
		return endpoints;
	}

	private record Endpoint(HttpMethod method, String path, JsonNode details) {

		@Override
		public String toString() {
			return this.method + " " + this.path;
		}

	}

}
