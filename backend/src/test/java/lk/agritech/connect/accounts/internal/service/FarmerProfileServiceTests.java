package lk.agritech.connect.accounts.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import lk.agritech.connect.accounts.internal.repository.FarmerQueries;
import lk.agritech.connect.accounts.internal.repository.FarmerQueries.FarmerRow;
import lk.agritech.connect.accounts.internal.repository.FarmerQueries.FarmerValues;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.accounts.internal.web.dto.FarmerDetails;
import lk.agritech.connect.accounts.internal.web.dto.SaveFarmerProfileRequest;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import org.junit.jupiter.api.Test;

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

/** Rules of the farmer profile that need no database (ATC-004). Made-up people only. */
class FarmerProfileServiceTests {

	/** 31 Dec 2026, 20:00 in UTC is already 1 Jan 2027 in Sri Lanka. */
	private static final Instant NEW_YEAR_IN_SRI_LANKA = Instant.parse("2026-12-31T20:00:00Z");

	private final FarmerQueries farmers = mock();

	private final UserQueries users = mock();

	private final BuyerProfileService buyers = mock();

	private final FarmerProfileService service = new FarmerProfileService(this.farmers, this.users, this.buyers,
			Clock.fixed(NEW_YEAR_IN_SRI_LANKA, ZoneId.of("Asia/Colombo")));

	@Test
	void theYearCountsInSriLanka() {
		given(this.users.districtExists(anyInt())).willReturn(true);
		given(this.farmers.find(7L)).willReturn(Optional.empty(),
				Optional.of(new FarmerRow("Test Farmer", new FarmerValues(4, null, "+94771234567", 2027, null))));

		this.service.save(7L, request(2027, "077 123 4567"));

		verify(this.farmers).insert(7L, new FarmerValues(4, null, "+94771234567", 2027, null));
	}

	@Test
	void aYearAfterThisOneIsRefusedAndNothingIsSaved() {
		given(this.users.districtExists(anyInt())).willReturn(true);
		given(this.farmers.find(7L)).willReturn(Optional.empty());

		assertThatExceptionOfType(InvalidInputException.class)
			.isThrownBy(() -> this.service.save(7L, request(2028, null)))
			.satisfies((ex) -> assertThat(ex.errors()).extracting(InvalidField::field)
				.containsExactly("profile.farmingSince"));

		verify(this.users, never()).setFullName(anyLong(), anyString());
		verify(this.farmers, never()).insert(anyLong(), any());
	}

	@Test
	void aDistrictThatIsNoLongerOfferedMayStayButNotBeChosen() {
		given(this.users.districtExists(4)).willReturn(false);
		given(this.farmers.find(7L))
			.willReturn(Optional.of(new FarmerRow("Test Farmer", new FarmerValues(4, null, null, null, null))));

		this.service.save(7L, request(null, null));

		verify(this.farmers).update(7L, new FarmerValues(4, null, null, null, null));
	}

	@Test
	void aNewNameIsCheckedAgainForAFarmerWhoAlsoBuys() {
		givenAFarmerNamed("Old Name");

		this.service.save(7L, request(null, null));

		verify(this.buyers).verifiedDetailsChanged(7L);
	}

	@Test
	void theSameNameKeepsTheBuyerBadge() {
		givenAFarmerNamed("Test Farmer");

		this.service.save(7L, request(null, null));

		verify(this.buyers, never()).verifiedDetailsChanged(anyLong());
	}

	private void givenAFarmerNamed(String name) {
		given(this.users.findById(7L))
			.willReturn(Optional.of(new UserRow(7L, name, "test.farmer@example.com", "en", true, "hash")));
		given(this.farmers.find(7L))
			.willReturn(Optional.of(new FarmerRow(name, new FarmerValues(4, null, null, null, null))));
	}

	private static SaveFarmerProfileRequest request(Integer farmingSince, String phone) {
		return new SaveFarmerProfileRequest("Test Farmer", new FarmerDetails(4, null, phone, farmingSince, null));
	}

}
