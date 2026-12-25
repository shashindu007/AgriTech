package lk.agritech.connect.accounts.internal.service;

import java.util.Optional;

import lk.agritech.connect.accounts.internal.domain.EmailAddress;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.web.dto.RegisterFarmerRequest;
import lk.agritech.connect.shared.error.ConflictException;
import org.junit.jupiter.api.Test;

import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Rules of registration that a database alone cannot show (ATC-001). */
class RegistrationServiceTests {

	private final UserQueries users = mock();

	private final PasswordEncoder encoder = mock();

	private final RegistrationService service = new RegistrationService(this.users, mock(), mock(), this.encoder);

	private final RegisterFarmerRequest request = new RegisterFarmerRequest("Test Farmer", "test@example.com",
			"paddy2026field", 4, null);

	@Test
	void anEmailTakenByARegistrationAtTheSameMomentIs409() {
		given(this.users.districtExists(anyInt())).willReturn(true);
		given(this.users.emailTaken(anyString())).willReturn(false);
		given(this.encoder.encode(anyString())).willReturn("hash");
		given(this.users.insertUser(anyString(), anyString(), anyString(), anyString())).willReturn(Optional.empty());

		assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> this.service.registerFarmer(this.request))
			.withMessage(RegistrationService.EMAIL_TAKEN);
		verify(this.users, never()).addRole(anyLong(), any());
		verify(this.users, never()).insertFarmerProfile(anyLong(), anyInt());
	}

	@Test
	void thePasswordIsHashedBeforeItIsSaved() {
		given(this.users.districtExists(anyInt())).willReturn(true);
		given(this.encoder.encode("paddy2026field")).willReturn("bcrypt-hash");
		given(this.users.insertUser("Test Farmer", "test@example.com", "bcrypt-hash", "SI"))
			.willReturn(Optional.of(7L));

		assertThat(this.service.registerFarmer(this.request).id()).isEqualTo(7L);
	}

	@Test
	void emailsAreComparedWithoutSpacesOrCase() {
		assertThat(EmailAddress.normalize("  Test.User@Example.COM ")).isEqualTo("test.user@example.com");
	}

	@Test
	void theRequestNeverPrintsThePassword() {
		assertThat(this.request.toString()).doesNotContain("paddy2026field").contains("password=****");
	}

}
