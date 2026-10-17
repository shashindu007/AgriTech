package lk.agritech.connect;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Checks that the OpenAPI description is served, and saves it to
 * {@code target/openapi.json} so the frontend can generate its API types from it without
 * a running server (ADR-006).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser
class OpenApiDocsTests {

	private static final Path SPEC_FILE = Path.of("target/openapi.json");

	@Test
	void servesOpenApiDescription(@Autowired MockMvcTester mvc) throws Exception {
		MvcTestResult result = mvc.get().uri("/v3/api-docs").exchange();

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.info.title").isEqualTo("AgriTech Connect API");
		Files.writeString(SPEC_FILE, result.getResponse().getContentAsString());
	}

}
