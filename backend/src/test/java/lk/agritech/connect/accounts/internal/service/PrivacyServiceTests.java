package lk.agritech.connect.accounts.internal.service;

import lk.agritech.connect.accounts.SharedContact;
import lk.agritech.connect.accounts.internal.repository.PrivacyQueries.ContactRow;
import lk.agritech.connect.accounts.internal.repository.PrivacyQueries.Sharing;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The one rule for what leaves the accounts module (ATC-006). Made-up people only. */
class PrivacyServiceTests {

	private static final ContactRow ALL = new ContactRow("Test Farmer", "+94771234567", "test@example.com",
			"Test Village", Sharing.NOTHING);

	@Test
	void nothingLeavesWhenNothingIsShared() {
		assertThat(PrivacyService.onlyShared(ALL)).isEqualTo(SharedContact.NOTHING);
	}

	@Test
	void eachChoiceShowsOnlyItsOwnDetail() {
		assertThat(PrivacyService.onlyShared(with(new Sharing(true, false, false, false))))
			.isEqualTo(new SharedContact("Test Farmer", null, null, null));
		assertThat(PrivacyService.onlyShared(with(new Sharing(false, true, false, false))))
			.isEqualTo(new SharedContact(null, "+94771234567", null, null));
		assertThat(PrivacyService.onlyShared(with(new Sharing(false, false, true, false))))
			.isEqualTo(new SharedContact(null, null, "test@example.com", null));
		assertThat(PrivacyService.onlyShared(with(new Sharing(false, false, false, true))))
			.isEqualTo(new SharedContact(null, null, null, "Test Village"));
	}

	@Test
	void aSharedDetailThatWasNeverGivenStaysEmpty() {
		ContactRow noPhone = new ContactRow("Test Farmer", null, "test@example.com", null,
				new Sharing(true, true, true, true));

		assertThat(PrivacyService.onlyShared(noPhone))
			.isEqualTo(new SharedContact("Test Farmer", null, "test@example.com", null));
	}

	@Test
	void theContactIsNeverPrinted() {
		assertThat(new SharedContact("Test Farmer", "+94771234567", "test@example.com", "Test Village"))
			.hasToString("SharedContact[****]");
	}

	private static ContactRow with(Sharing sharing) {
		return new ContactRow(ALL.name(), ALL.phone(), ALL.email(), ALL.village(), sharing);
	}

}
