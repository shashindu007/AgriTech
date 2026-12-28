package lk.agritech.connect.accounts.internal.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.accounts.internal.repository.VerificationQueries;
import lk.agritech.connect.accounts.internal.web.dto.VerificationResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** When a farmer or buyer may ask, and when the badge goes (ATC-091). Made-up people. */
class ProfileVerificationServiceTests {

	private static final long USER = 7;

	private final VerificationQueries verifications = mock();

	private final UserQueries users = mock();

	private final AccountsAuditTrail audit = mock();

	private final ProfileVerificationService service = new ProfileVerificationService(this.verifications, this.users,
			this.audit);

	@BeforeEach
	void givenAUser() {
		given(this.users.findById(USER))
			.willReturn(Optional.of(new UserRow(USER, "Test Person", "test.person@example.com", "EN", true, "hash")));
	}

	@Test
	void whoNeverAskedHasNoStatus() {
		assertThat(this.service.status(USER, Role.FARMER)).isEqualTo(VerificationResponse.NONE);
	}

	@Test
	void askingNeedsAPhoneNumber() {
		assertThatExceptionOfType(InvalidInputException.class)
			.isThrownBy(() -> this.service.ask(USER, Role.FARMER, null))
			.satisfies(
					(ex) -> assertThat(ex.errors()).extracting(InvalidField::field).containsExactly("profile.phone"));

		verifyNoInteractions(this.verifications);
	}

	@Test
	void askingTwiceIsAConflict() {
		given(this.verifications.insert(USER, Role.FARMER)).willReturn(Optional.empty());

		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.ask(USER, Role.FARMER, "+94771234567"));
	}

	@Test
	void theSameNameChangesNothing() {
		assertThat(this.service.rename(USER, "Test Person")).isFalse();

		verifyNoInteractions(this.verifications);
		verify(this.users, never()).setFullName(anyLong(), anyString());
	}

	@Test
	void aNewNameTakesTheFarmerAndTheBuyerBadge() {
		given(this.verifications.removeApproval(USER, Role.FARMER, null)).willReturn(Optional.of(1L));
		given(this.verifications.removeApproval(USER, Role.BUYER, null)).willReturn(Optional.of(2L));

		assertThat(this.service.rename(USER, "New Name")).isTrue();

		verify(this.users).setFullName(USER, "New Name");
		verify(this.audit).verificationRemoved(1L, USER, Role.FARMER, USER);
		verify(this.audit).verificationRemoved(2L, USER, Role.BUYER, USER);
	}

	@ParameterizedTest
	@EnumSource(names = { "DEALER", "OFFICER" })
	void anApprovedDealerOrOfficerKeepsTheName(Role role) {
		given(this.verifications.approvedAmong(List.of(USER), role.name())).willReturn(Set.of(USER));

		assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> this.service.rename(USER, "New Name"));

		verify(this.users, never()).setFullName(anyLong(), anyString());
		verify(this.verifications, never()).removeApproval(anyLong(), any(), any());
	}

	@Test
	void anOpenRequestIsMadeNewWhenACheckedDetailChanges() {
		given(this.verifications.deleteOpen(USER, Role.FARMER)).willReturn(true);

		this.service.checkedDetailsChanged(USER, Role.FARMER);

		verify(this.verifications).insert(USER, Role.FARMER);
	}

	@Test
	void nothingIsAskedForAUserWhoDidNotAsk() {
		this.service.checkedDetailsChanged(USER, Role.FARMER);

		verify(this.verifications, never()).insert(anyLong(), any());
	}

}
