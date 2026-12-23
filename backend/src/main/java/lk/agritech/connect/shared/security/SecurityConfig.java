package lk.agritech.connect.shared.security;

import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Who may call what. Stateless: every request brings its own access token in
 * {@code Authorization: Bearer}, the server keeps no login session. Everything not listed
 * as public needs a valid token (deny by default). Role and owner checks are done per
 * endpoint with {@code @PreAuthorize} and in the services (see {@code package-info}).
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

	/** Open without a token. Register and sign-in endpoints are added by accounts. */
	static final String[] PUBLIC_POST = { "/api/accounts/register", "/api/accounts/sign-in" };

	/**
	 * Read-only and open without a token: the district list of the sign-up form
	 * (ATC-001), needed before the person has an account. It holds no personal data.
	 */
	static final String[] PUBLIC_GET = { "/api/accounts/register/form-options" };

	static final String[] PUBLIC_ANY = { "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/health", "/error" };

	/**
	 * S4502 (CSRF disabled) reviewed as safe: CSRF needs credentials the browser attaches
	 * by itself (cookies, sessions). Here there is no session and the token travels only
	 * in the {@code Authorization} header, which a cross-site request cannot set. Revisit
	 * when the refresh-token cookie is added.
	 */
	@Bean
	@SuppressWarnings("java:S4502")
	SecurityFilterChain securityFilterChain(HttpSecurity http, ProblemAuthenticationEntryPoint entryPoint,
			ProblemAccessDeniedHandler accessDeniedHandler) {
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
				.accessDeniedHandler(accessDeniedHandler));
		return http.build();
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
