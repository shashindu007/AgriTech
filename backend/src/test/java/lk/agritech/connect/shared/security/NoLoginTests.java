package lk.agritech.connect.shared.security;

import java.util.List;
import java.util.stream.Stream;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.ApiEndpoints.Endpoint;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nobody gets anything from a private endpoint without signing in (ATC-100): a real
 * request to each of them. A new endpoint is tested by itself.
 */
@IntegrationTest
@AutoConfigureMockMvc
class NoLoginTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping mappings;

	@TestFactory
	Stream<DynamicTest> everyPrivateEndpointNeedsAToken() {
		List<Endpoint> endpoints = ApiEndpoints.of(this.mappings)
			.stream()
			.filter((endpoint) -> !endpoint.isPublic())
			.toList();
		assertThat(endpoints).hasSizeGreaterThan(100);
		return endpoints.stream().map((endpoint) -> DynamicTest.dynamicTest(endpoint.name(), () -> {
			assertRefused(call(endpoint, null));
			assertRefused(call(endpoint, "Bearer not-a-real-token"));
			// Only our own tokens, no other way to sign in
			assertRefused(call(endpoint, "Basic dGVzdDp0ZXN0"));
		}));
	}

	private MvcTestResult call(Endpoint endpoint, String authorization) {
		var request = this.mvc.method(HttpMethod.valueOf(endpoint.method())).uri(endpoint.withId(1));
		return ((authorization != null) ? request.header(HttpHeaders.AUTHORIZATION, authorization) : request)
			.exchange();
	}

	private static void assertRefused(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNAUTHORIZED");
		assertThat(result).bodyText().doesNotContain("Exception");
	}

}
