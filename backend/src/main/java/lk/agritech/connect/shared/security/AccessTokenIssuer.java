package lk.agritech.connect.shared.security;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Creates access tokens. Sign-in (accounts module) calls it after the password is
 * checked. The token holds only the user ID ({@code sub}) and the role names
 * ({@code roles}), so no personal data travels in it.
 */
@Component
public class AccessTokenIssuer {

	/** Claim with the role names, for example {@code ["FARMER"]}. */
	public static final String ROLES_CLAIM = "roles";

	private final JwtEncoder encoder;

	private final JwtProperties properties;

	AccessTokenIssuer(JwtEncoder encoder, JwtProperties properties) {
		this.encoder = encoder;
		this.properties = properties;
	}

	/**
	 * @param userId {@code users.id} of the signed-in user
	 * @param roles role names without a prefix, for example {@code FARMER}
	 */
	public AccessToken issue(long userId, Set<String> roles) {
		// JWT times are whole seconds; keep expiresAt equal to the "exp" in the token
		Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		Instant expiresAt = now.plus(this.properties.accessTokenTtl());
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(this.properties.issuer())
			.subject(Long.toString(userId))
			.issuedAt(now)
			.expiresAt(expiresAt)
			.claim(ROLES_CLAIM, List.copyOf(roles))
			.build();
		JwsHeader header = JwsHeader.with(JwtConfig.ALGORITHM).build();
		String value = this.encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new AccessToken(value, expiresAt);
	}

}
