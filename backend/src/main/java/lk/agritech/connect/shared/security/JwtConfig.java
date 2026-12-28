package lk.agritech.connect.shared.security;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Signs and checks access tokens with one shared secret (HS256). The decoder accepts a
 * token only if the signature, the issuer and the expiry time are all valid and the
 * account is not blocked.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
class JwtConfig {

	static final MacAlgorithm ALGORITHM = MacAlgorithm.HS256;

	@Bean
	JwtEncoder jwtEncoder(JwtProperties properties) {
		return NimbusJwtEncoder.withSecretKey(properties.secretKey()).algorithm(ALGORITHM).build();
	}

	@Bean
	JwtDecoder jwtDecoder(JwtProperties properties, ObjectProvider<BlockedAccounts> blockedAccounts) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(properties.secretKey())
			.macAlgorithm(ALGORITHM)
			.build();
		OAuth2TokenValidator<Jwt> token = JwtValidators.createDefaultWithIssuer(properties.issuer());
		OAuth2TokenValidator<Jwt> account = new BlockedAccountValidator(blockedAccounts);
		// In this order: the account is looked up only for a token that is really ours
		decoder.setJwtValidator((jwt) -> {
			OAuth2TokenValidatorResult result = token.validate(jwt);
			return result.hasErrors() ? result : account.validate(jwt);
		});
		return decoder;
	}

}
