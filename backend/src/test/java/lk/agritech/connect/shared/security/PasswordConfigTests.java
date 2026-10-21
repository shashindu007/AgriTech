package lk.agritech.connect.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordConfigTests {

	private final PasswordEncoder encoder = new PasswordConfig().passwordEncoder();

	@Test
	void storesABcryptHashNotThePassword() {
		String hash = this.encoder.encode("correct horse battery");

		assertThat(hash).isNotEqualTo("correct horse battery").startsWith("$2").contains("$12$");
	}

	@Test
	void matchesOnlyTheRightPassword() {
		String hash = this.encoder.encode("correct horse battery");

		assertThat(this.encoder.matches("correct horse battery", hash)).isTrue();
		assertThat(this.encoder.matches("wrong horse battery", hash)).isFalse();
	}

	@Test
	void samePasswordGivesADifferentHashEachTime() {
		assertThat(this.encoder.encode("correct horse battery"))
			.isNotEqualTo(this.encoder.encode("correct horse battery"));
	}

}
