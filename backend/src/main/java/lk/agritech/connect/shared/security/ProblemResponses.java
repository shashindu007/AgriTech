package lk.agritech.connect.shared.security;

import java.io.IOException;
import java.net.URI;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServletServerHttpResponse;

/**
 * Writes a {@link ProblemDetail} from a Spring Security handler, which runs before Spring
 * MVC and so cannot use the global exception handler. The converter writes the extra
 * properties ({@code code}) at the top level, like Spring MVC does.
 */
final class ProblemResponses {

	private static final JacksonJsonHttpMessageConverter CONVERTER = new JacksonJsonHttpMessageConverter();

	private ProblemResponses() {
	}

	static void write(HttpServletRequest request, HttpServletResponse response, ProblemDetail problem)
			throws IOException {
		problem.setInstance(URI.create(request.getRequestURI()));
		response.setStatus(problem.getStatus());
		try (ServletServerHttpResponse output = new ServletServerHttpResponse(response)) {
			CONVERTER.write(problem, MediaType.APPLICATION_PROBLEM_JSON, output);
		}
	}

}
