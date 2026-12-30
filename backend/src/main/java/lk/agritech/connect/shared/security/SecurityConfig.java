package lk.agritech.connect.shared.security;

import java.util.Arrays;

import lk.agritech.connect.shared.error.ApiProblem;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.limit.LimitProperties;
import lk.agritech.connect.shared.limit.RateLimiter;
import lk.agritech.connect.shared.limit.RequestLimitFilter;

import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.header.writers.ContentSecurityPolicyHeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Who may call what. Stateless: every request brings its own access token in
 * {@code Authorization: Bearer}, the server keeps no login session. Everything not listed
 * as public needs a valid token (deny by default). Role and owner checks are done per
 * endpoint with {@code @PreAuthorize} and in the services (see {@code package-info}).
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

	/**
	 * Open without an access token. Refresh and sign-out are called when the access token
	 * may already be expired; they work with the refresh cookie instead (ATC-002). The
	 * password reset is for people who cannot sign in (ATC-003). The unsubscribe link of
	 * an email works without signing in: its code can only switch emails off (ATC-087).
	 */
	static final String[] PUBLIC_POST = { "/api/accounts/register", "/api/accounts/register/buyer",
			"/api/accounts/register/dealer", "/api/accounts/register/officer", "/api/accounts/sign-in",
			"/api/accounts/auth/refresh", "/api/accounts/auth/sign-out", "/api/accounts/password-reset/request",
			"/api/accounts/password-reset/confirm", "/api/notifications/unsubscribe" };

	/**
	 * Read-only and open without a token: the district list of the sign-up form
	 * (ATC-001), needed before the person has an account. It holds no personal data.
	 * Uploaded files on a laptop are open too, but only with the signature of a link that
	 * our own server made a few minutes before (ATC-101).
	 */
	static final String[] PUBLIC_GET = { "/api/accounts/register/form-options", "/api/shared/files/content/{key}" };

	/**
	 * The API description with its test page. Off in production (application.properties).
	 */
	private static final String[] API_DOCS = { "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html" };

	static final String[] PUBLIC_ANY = { API_DOCS[0], API_DOCS[1], API_DOCS[2], "/health", "/error" };

	/** The API sends data, never a page: a browser that opens an answer runs nothing. */
	static final String CONTENT_POLICY = "default-src 'none'; frame-ancestors 'none'";

	static final String PERMISSIONS_POLICY = "camera=(), geolocation=(), microphone=(), payment=()";

	static final String TOO_MANY = "Too many requests. Wait a moment and try again.";

	/** One year, as securityheaders.com asks for. */
	private static final long HTTPS_ONLY_SECONDS = 31_536_000;

	/**
	 * S4502 (CSRF disabled) reviewed as safe: CSRF needs credentials the browser attaches
	 * by itself. The access token travels only in the {@code Authorization} header, which
	 * a cross-site request cannot set. The one cookie, the refresh token, is
	 * {@code SameSite=Strict} and is sent only to {@code /api/accounts/auth}; the
	 * endpoints there also refuse requests that the browser marks as coming from another
	 * site.
	 */
	@Bean
	@SuppressWarnings("java:S4502")
	SecurityFilterChain securityFilterChain(HttpSecurity http, ProblemAuthenticationEntryPoint entryPoint,
			ProblemAccessDeniedHandler accessDeniedHandler, RateLimiter limiter, LimitProperties limits) {
		http.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.csrf(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			.authorizeHttpRequests((requests) -> requests.requestMatchers(HttpMethod.POST, PUBLIC_POST)
				.permitAll()
				.requestMatchers(HttpMethod.GET, PUBLIC_GET)
				.permitAll()
				.requestMatchers(PUBLIC_ANY)
				.permitAll()
				// Only on the private management port, which is never published.
				// On the public port /actuator/** stays closed.
				.requestMatchers(EndpointRequest.toAnyEndpoint())
				.permitAll()
				.anyRequest()
				.authenticated())
			.oauth2ResourceServer((resourceServer) -> resourceServer
				.jwt((jwt) -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
				.authenticationEntryPoint(entryPoint)
				.accessDeniedHandler(accessDeniedHandler))
			.exceptionHandling((exceptions) -> exceptions.authenticationEntryPoint(entryPoint)
				.accessDeniedHandler(accessDeniedHandler))
			.headers(SecurityConfig::headers)
			// Behind the access rules: a request without a needed token is a 401 first
			.addFilterAfter(
					new RequestLimitFilter(limiter, limits, (request, response) -> ProblemResponses.write(request,
							response, ApiProblem.of(ErrorCode.TOO_MANY_REQUESTS, TOO_MANY))),
					AuthorizationFilter.class);
		return http.build();
	}

	/**
	 * On top of the headers Spring Security sends by itself (nosniff, no frames, no
	 * caching). HTTPS ends at Cloudflare and Caddy, so the server sees HTTP: the "HTTPS
	 * only" header is sent always, and browsers ignore it on plain HTTP.
	 */
	private static void headers(HeadersConfigurer<HttpSecurity> headers) {
		RequestMatcher docs = new OrRequestMatcher(Arrays.stream(API_DOCS)
			.<RequestMatcher>map(PathPatternRequestMatcher.withDefaults()::matcher)
			.toList());
		headers
			.httpStrictTransportSecurity(
					(https) -> https.requestMatcher(AnyRequestMatcher.INSTANCE).maxAgeInSeconds(HTTPS_ONLY_SECONDS))
			.referrerPolicy((referrer) -> referrer.policy(ReferrerPolicy.NO_REFERRER))
			.permissionsPolicyHeader((permissions) -> permissions.policy(PERMISSIONS_POLICY))
			// The test page needs its own scripts and styles
			.addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(new NegatedRequestMatcher(docs),
					new ContentSecurityPolicyHeaderWriter(CONTENT_POLICY)));
	}

	/**
	 * The user ID ({@code sub}) becomes the principal name, and each role in the
	 * {@code roles} claim becomes an authority with the {@code ROLE_} prefix, so
	 * {@code @PreAuthorize("hasRole('FARMER')")} works.
	 */
	static JwtAuthenticationConverter jwtAuthenticationConverter() {
		JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
		roles.setAuthoritiesClaimName(AccessTokenIssuer.ROLES_CLAIM);
		roles.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(roles);
		return converter;
	}

}
