package lk.agritech.connect.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;

/** The 401 and 403 answers from Spring Security use the shared error format. */
class ProblemHandlersTests {

	private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/farms/plots");

	private final MockHttpServletResponse response = new MockHttpServletResponse();

	@Test
	void notSignedInIs401() throws Exception {
		new ProblemAuthenticationEntryPoint().commence(this.request, this.response,
				new InsufficientAuthenticationException("no token"));

		assertProblem(401, "UNAUTHORIZED", "Sign-in needed", ProblemAuthenticationEntryPoint.DETAIL);
		assertThat(this.response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
		assertThat(this.response.getContentAsString()).doesNotContain("no token");
	}

	@Test
	void wrongRoleIs403() throws Exception {
		new ProblemAccessDeniedHandler().handle(this.request, this.response, new AccessDeniedException("no"));

		assertProblem(403, "FORBIDDEN", "Not allowed", ProblemAccessDeniedHandler.DETAIL);
	}

	private void assertProblem(int status, String code, String title, String detail) throws Exception {
		assertThat(this.response.getStatus()).isEqualTo(status);
		assertThat(MediaType.parseMediaType(this.response.getContentType()))
			.isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		DocumentContext body = JsonPath.parse(this.response.getContentAsString());
		assertThat(body.read("$.status", Integer.class)).isEqualTo(status);
		assertThat(body.read("$.code", String.class)).isEqualTo(code);
		assertThat(body.read("$.title", String.class)).isEqualTo(title);
		assertThat(body.read("$.detail", String.class)).isEqualTo(detail);
		assertThat(body.read("$.instance", String.class)).isEqualTo("/api/farms/plots");
	}

}
