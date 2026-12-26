package lk.agritech.connect.accounts.internal.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Removing a verification takes the role away only when the approval gave it. */
class RoleTests {

	@ParameterizedTest
	@CsvSource({ "FARMER, true", "BUYER, true", "DEALER, false", "OFFICER, false", "ADMIN, false" })
	void aVerificationIsOnlyABadgeForWhoeverHasTheRoleFromTheSignUp(Role role, boolean badgeOnly) {
		assertThat(role.isBadgeOnly()).isEqualTo(badgeOnly);
	}

}
