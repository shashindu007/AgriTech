package lk.agritech.connect.shared.security;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import lk.agritech.connect.IntegrationTest;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.server.PathContainer;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.method.PreAuthorizeAuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.util.SimpleMethodInvocation;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Who may call every endpoint of the application (ATC-009). The endpoints are read from
 * the running application, so a new one cannot be forgotten: without a permission check,
 * or without a line in {@link #RULES}, these tests fail.
 */
@IntegrationTest
class EndpointPermissionTests {

	private static final Set<String> ALL_ROLES = Set.of("FARMER", "BUYER", "DEALER", "OFFICER", "ADMIN");

	/** The first line that matches counts, so special cases come before their module. */
	private static final Map<String, Set<String>> RULES = new LinkedHashMap<>();

	static {
		RULES.put("POST /api/admin/reports", ALL_ROLES);
		RULES.put("/api/admin/**", Set.of("ADMIN"));
		RULES.put("/api/accounts/me", ALL_ROLES);
		RULES.put("/api/accounts/me/**", ALL_ROLES);
		RULES.put("/api/accounts/application/**", ALL_ROLES);
		RULES.put("/api/accounts/buyer-profile/**", Set.of("BUYER"));
		RULES.put("/api/accounts/farmer-profile/**", Set.of("FARMER"));
		RULES.put("/api/shared/districts", ALL_ROLES);
		RULES.put("/api/shared/units", ALL_ROLES);
		RULES.put("/api/shared/files/**", ALL_ROLES);
		RULES.put("/api/notifications/**", ALL_ROLES);
		RULES.put("/api/farms/**", Set.of("FARMER"));
		RULES.put("/api/crops/crops/**", ALL_ROLES);
		RULES.put("/api/crops/**", Set.of("FARMER"));
		RULES.put("/api/finance/**", Set.of("FARMER"));
		RULES.put("/api/guidance/announcements", ALL_ROLES);
		RULES.put("/api/guidance/articles/mine/**", Set.of("OFFICER"));
		RULES.put("/api/guidance/**", Set.of("FARMER", "OFFICER", "ADMIN"));
		RULES.put("/api/prices/alerts/**", Set.of("FARMER"));
		RULES.put("/api/prices/**", Set.of("FARMER", "BUYER", "ADMIN"));
		RULES.put("GET /api/marketplace/listings", Set.of("FARMER", "BUYER", "ADMIN"));
		RULES.put("/api/marketplace/listings/filter-options", Set.of("FARMER", "BUYER", "ADMIN"));
		RULES.put("GET /api/marketplace/listings/mine", Set.of("FARMER"));
		RULES.put("GET /api/marketplace/listings/sources", Set.of("FARMER"));
		RULES.put("GET /api/marketplace/listings/*", Set.of("FARMER", "BUYER", "ADMIN"));
		RULES.put("POST /api/marketplace/listings/*/offers", Set.of("BUYER"));
		RULES.put("GET /api/marketplace/listings/*/offers/mine", Set.of("BUYER"));
		RULES.put("GET /api/marketplace/offers/mine", Set.of("BUYER"));
		RULES.put("PUT /api/marketplace/offers/*", Set.of("BUYER"));
		RULES.put("POST /api/marketplace/offers/*/withdraw", Set.of("BUYER"));
		RULES.put("POST /api/marketplace/offers/*/accept", Set.of("FARMER"));
		RULES.put("POST /api/marketplace/offers/*/reject", Set.of("FARMER"));
		RULES.put("/api/marketplace/orders/**", Set.of("FARMER", "BUYER"));
		RULES.put("/api/marketplace/listings/**", Set.of("FARMER"));
		RULES.put("/api/inputshop/product-categories", Set.of("DEALER"));
		RULES.put("GET /api/inputshop/products", Set.of("FARMER", "ADMIN"));
		RULES.put("/api/inputshop/products/filter-options", Set.of("FARMER", "ADMIN"));
		RULES.put("/api/inputshop/products/**", Set.of("DEALER"));
		RULES.put("/api/inputshop/dealer-profile", Set.of("DEALER"));
		RULES.put("/api/inputshop/orders/received/**", Set.of("DEALER"));
		RULES.put("GET /api/inputshop/dealers/*", ALL_ROLES);
		RULES.put("/api/weather/alerts/**", Set.of("FARMER"));
		RULES.put("/api/weather/forecast/plots/**", Set.of("FARMER"));
		RULES.put("/api/weather/**", Set.of("FARMER", "ADMIN"));
	}

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping mappings;

	@Test
	void everyEndpointHasAPermissionCheckOrIsPublicOnPurpose() {
		Set<String> unchecked = new TreeSet<>();
		endpoints().forEach((endpoint) -> {
			if (preAuthorize(endpoint.handler()) == null) {
				unchecked.add(endpoint.name());
			}
		});

		Set<String> publicOnPurpose = new TreeSet<>();
		Arrays.stream(SecurityConfig.PUBLIC_POST).forEach((path) -> publicOnPurpose.add("POST " + path));
		Arrays.stream(SecurityConfig.PUBLIC_GET).forEach((path) -> publicOnPurpose.add("GET " + path));
		assertThat(unchecked).isEqualTo(publicOnPurpose);
	}

	@Test
	void eachRoleMayCallOnlyWhatTheTableSays() {
		PreAuthorizeAuthorizationManager checks = new PreAuthorizeAuthorizationManager();
		List<String> wrong = new ArrayList<>();
		for (Endpoint endpoint : endpoints()) {
			if (preAuthorize(endpoint.handler()) == null) {
				continue;
			}
			Set<String> expected = rolesFor(endpoint);
			for (String role : ALL_ROLES) {
				if (allows(checks, endpoint.handler(), role) != expected.contains(role)) {
					wrong.add(role + " " + endpoint.name() + ": expected "
							+ (expected.contains(role) ? "allowed" : "refused"));
				}
			}
		}

		assertThat(wrong).isEmpty();
	}

	private List<Endpoint> endpoints() {
		List<Endpoint> endpoints = new ArrayList<>();
		this.mappings.getHandlerMethods().forEach((mapping, handler) -> {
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

	private static Set<String> rolesFor(Endpoint endpoint) {
		for (Map.Entry<String, Set<String>> rule : RULES.entrySet()) {
			String[] parts = rule.getKey().split(" ");
			boolean methodMatches = parts.length == 1 || parts[0].equals(endpoint.method());
			PathPattern pattern = PathPatternParser.defaultInstance.parse(parts[parts.length - 1]);
			if (methodMatches && pattern.matches(PathContainer.parsePath(endpoint.path()))) {
				return rule.getValue();
			}
		}
		throw new AssertionError("Add a line to RULES: who may call " + endpoint.name() + "?");
	}

	private static boolean allows(PreAuthorizeAuthorizationManager checks, HandlerMethod handler, String role) {
		Authentication user = new TestingAuthenticationToken("1", null, "ROLE_" + role);
		Object[] noArguments = new Object[handler.getMethodParameters().length];
		AuthorizationResult result = checks.authorize(() -> user,
				new SimpleMethodInvocation(new Object(), handler.getMethod(), noArguments) {
					@Override
					public Object getThis() {
						return handler.getBeanType();
					}
				});
		return result != null && result.isGranted();
	}

	private static PreAuthorize preAuthorize(HandlerMethod handler) {
		PreAuthorize onMethod = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), PreAuthorize.class);
		return (onMethod != null) ? onMethod
				: AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), PreAuthorize.class);
	}

	private record Endpoint(String method, String path, HandlerMethod handler) {

		String name() {
			return this.method + " " + this.path;
		}

	}

}
