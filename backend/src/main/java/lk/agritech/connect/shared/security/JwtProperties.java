package lk.agritech.connect.shared.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings for the JWT access tokens ({@code agritech.security.jwt.*} in
 * application.properties).
 *
 * @param secret signing key (HS256), from env {@code JWT_SECRET}; at least 32 bytes
 * @param issuer written into every token and checked on every request
 * @param accessTokenTtl how long an access token is valid
 */
@ConfigurationProperties("agritech.security.jwt")
public record JwtProperties(String secret, @DefaultValue("agritech-connect") String issuer,
		@DefaultValue("15m") Duration accessTokenTtl) {

	/** HS256 needs a key of at least 256 bits. */
	static final int MIN_SECRET_BYTES = 32;

	public JwtProperties {
		if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
			throw new IllegalStateException("agritech.security.jwt.secret (env JWT_SECRET) must be at least "
					+ MIN_SECRET_BYTES + " bytes. Make one with: openssl rand -base64 48");
		}
	}

	SecretKey secretKey() {
		return new SecretKeySpec(this.secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

	/** Never print the secret, for example in a startup error or a debug log. */
	@Override
	public String toString() {
		return "JwtProperties[secret=****, issuer=" + this.issuer + ", accessTokenTtl=" + this.accessTokenTtl + "]";
	}

}
