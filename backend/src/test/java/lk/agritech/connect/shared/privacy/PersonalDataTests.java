package lk.agritech.connect.shared.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PersonalDataTests {

	@Test
	void hidesSriLankanPhoneNumbers() {
		assertThat(PersonalData.scrub("call 0771234567")).isEqualTo("call [phone]");
		assertThat(PersonalData.scrub("call 94771234567")).isEqualTo("call [phone]");
		assertThat(PersonalData.scrub("call +94 77 123 4567")).isEqualTo("call [phone]");
		assertThat(PersonalData.scrub("call 077-123-4567")).isEqualTo("call [phone]");
	}

	@Test
	void keepsABareNineDigitNumberBecauseItCouldBeAnId() {
		assertThat(PersonalData.scrub("order 771234567")).isEqualTo("order 771234567");
	}

	@Test
	void hidesEmailAddresses() {
		assertThat(PersonalData.scrub("sent to nimal.perera+farm@example.lk")).isEqualTo("sent to [email]");
	}

	@Test
	void hidesExactMapPointsButKeepsNormalDecimals() {
		assertThat(PersonalData.scrub("plot at 6.927079, 79.861243")).isEqualTo("plot at [location], [location]");
		assertThat(PersonalData.scrub("price 125.50, area 0.405")).isEqualTo("price 125.50, area 0.405");
	}

	@Test
	void leavesNullAlone() {
		assertThat(PersonalData.scrub(null)).isNull();
		assertThat(PersonalData.stripQuery(null)).isNull();
	}

	@Test
	void dropsTheQueryStringOfAUrl() {
		assertThat(PersonalData.stripQuery("https://api.example/api/farms/plots?phone=0771234567"))
			.isEqualTo("https://api.example/api/farms/plots");
		assertThat(PersonalData.stripQuery("/api/farms/plots/12")).isEqualTo("/api/farms/plots/12");
	}

}
