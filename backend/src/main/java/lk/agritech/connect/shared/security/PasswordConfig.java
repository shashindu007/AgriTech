package lk.agritech.connect.shared.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * The one {@link PasswordEncoder} of the application: BCrypt, as the team rules require.
 * Modules inject {@code PasswordEncoder} to hash a new password ({@code encode}) and to
 * check a password at sign-in ({@code matches}). Never store or log the plain password.
 */
@Configuration(proxyBeanMethods = false)
class PasswordConfig {

	/**
	 * Cost 12: a fraction of a second per hash, slow enough to make guessing expensive.
	 */
	static final int BCRYPT_STRENGTH = 12;

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder(BCRYPT_STRENGTH);
	}

}
