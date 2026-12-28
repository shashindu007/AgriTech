package lk.agritech.connect.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Access tokens without Spring: settings, issuing, reading back and role mapping. */
class JwtTokenTests {

	private static final String SECRET = "test-only-jwt-secret-0123456789-abcdefghij";

	private static final Duration TTL = Duration.ofMinutes(15);

	private final JwtProperties properties = new JwtProperties(SECRET, "agritech-connect", TTL);

	private final JwtConfig config = new JwtConfig();

	private final AccessTokenIssuer issuer = new AccessTokenIssuer(this.config.jwtEncoder(this.properties),
			this.properties);

	private final JwtDecoder decoder = this.config.jwtDecoder(this.properties,
			new StaticListableBeanFactory(Map.of("blocked", (BlockedAccounts) (userId) -> userId == 8))
				.getBeanProvider(BlockedAccounts.class));

	@Test
	void secretMustBeAtLeast32Bytes() {
		assertThatIllegalStateException().isThrownBy(() -> new JwtProperties("too-short", "agritech-connect", TTL))
			.withMessageContaining("JWT_SECRET")
			.withMessageNotContaining("too-short");
		assertThatIllegalStateException().isThrownBy(() -> new JwtProperties(null, "agritech-connect", TTL));
	}

	@Test
	void secretAndTokenAreNeverPrinted() {
		assertThat(this.properties.toString()).doesNotContain(SECRET);
		AccessToken token = this.issuer.issue(7, Set.of("FARMER"));
		assertThat(token.toString()).doesNotContain(token.value());
	}

	@Test
	void issuedTokenHoldsUserIdRolesAndExpiresIn15Minutes() {
		AccessToken token = this.issuer.issue(7, Set.of("FARMER"));

		Jwt jwt = this.decoder.decode(token.value());
		assertThat(jwt.getSubject()).isEqualTo("7");
		assertThat(jwt.getClaimAsStringList("roles")).containsExactly("FARMER");
		assertThat(jwt.getClaimAsString("iss")).isEqualTo("agritech-connect");
		assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(TTL);
		assertThat(jwt.getExpiresAt()).isEqualTo(token.expiresAt());
	}

	@Test
	void theTokenOfABlockedAccountIsRefused() {
		String token = this.issuer.issue(8, Set.of("FARMER")).value();

		assertThatExceptionOfType(JwtValidationException.class).isThrownBy(() -> this.decoder.decode(token));
	}

	@Test
	void rolesBecomeRoleAuthoritiesAndUserIdIsThePrincipalName() {
		Jwt jwt = this.decoder.decode(this.issuer.issue(7, Set.of("FARMER", "BUYER")).value());

		JwtAuthenticationToken authentication = (JwtAuthenticationToken) SecurityConfig.jwtAuthenticationConverter()
			.convert(jwt);

		assertThat(authentication.getName()).isEqualTo("7");
		// Spring Security also adds FACTOR_BEARER (how the user signed in); only roles
		// matter here
		assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
			.filteredOn((authority) -> authority.startsWith("ROLE_"))
			.containsExactlyInAnyOrder("ROLE_FARMER", "ROLE_BUYER");
	}

}
