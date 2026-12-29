package lk.agritech.connect.weather.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class DistrictTownTests {

	@Test
	void everyDistrictHasATown() {
		assertThat(IntStream.rangeClosed(1, 25)).allMatch((id) -> DistrictTown.ofDistrict(id).isPresent());
		assertThat(DistrictTown.ofDistrict(26)).isEmpty();
	}

	@ParameterizedTest
	@EnumSource
	void everyTownIsInSriLanka(DistrictTown town) {
		assertThat(town.point().latitude()).isBetween(new BigDecimal("5.9"), new BigDecimal("9.9"));
		assertThat(town.point().longitude()).isBetween(new BigDecimal("79.6"), new BigDecimal("81.9"));
	}

	@Test
	void noTwoTownsShareASavedForecast() {
		assertThat(Arrays.stream(DistrictTown.values()).map((town) -> town.point().gridKey())).doesNotHaveDuplicates();
	}

	@Test
	void gridKeyIsRoundedToTwoDecimals() {
		assertThat(DistrictTown.KANDY.point().gridKey()).isEqualTo("7.29,80.63");
		assertThat(DistrictTown.NUWARA_ELIYA.point().gridKey()).isEqualTo("6.97,80.78");
	}

}
