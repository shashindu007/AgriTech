package lk.agritech.connect.shared.security;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.http.server.PathContainer;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.pattern.PathPatternParser;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * All our endpoints, read from the running application. A test that uses this list also
 * covers the endpoint that somebody adds tomorrow.
 */
final class ApiEndpoints {

	private ApiEndpoints() {
	}

	static List<Endpoint> of(RequestMappingHandlerMapping mappings) {
		List<Endpoint> endpoints = new ArrayList<>();
		mappings.getHandlerMethods().forEach((mapping, handler) -> {
			if (handler.getBeanType().getName().startsWith("lk.agritech.connect.")) {
				mapping.getMethodsCondition()
					.getMethods()
					.forEach((method) -> mapping.getPatternValues()
						.forEach((path) -> endpoints.add(new Endpoint(method.name(), path, handler))));
			}
		});
		assertThat(endpoints).hasSizeGreaterThan(50);
		return endpoints;
	}

	/**
	 * One endpoint.
	 *
	 * @param path for example {@code /api/farms/plots/{id}}
	 */
	record Endpoint(String method, String path, HandlerMethod handler) {

		String name() {
			return this.method + " " + this.path;
		}

		boolean hasId() {
			return this.path.contains("{");
		}

		/** The path with this number in the place of every ID. */
		String withId(long id) {
			return this.path.replaceAll("\\{[^}]+}", String.valueOf(id));
		}

		boolean isPublic() {
			return "POST".equals(this.method) && matches(SecurityConfig.PUBLIC_POST)
					|| "GET".equals(this.method) && matches(SecurityConfig.PUBLIC_GET);
		}

		private boolean matches(String[] patterns) {
			return Arrays.stream(patterns)
				.anyMatch((pattern) -> PathPatternParser.defaultInstance.parse(pattern)
					.matches(PathContainer.parsePath(this.path)));
		}

	}

}
