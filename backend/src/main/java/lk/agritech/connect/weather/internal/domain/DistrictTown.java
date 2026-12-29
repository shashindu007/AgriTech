package lk.agritech.connect.weather.internal.domain;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;

/**
 * The main town of each district, with the same fixed IDs as the {@code districts} table.
 * Used when a farmer chooses a district, and for a farm without a place (ATC-031).
 * <p>
 * Coordinates: GeoNames, read through the Open-Meteo geocoding API on 20 Dec 2026.
 */
public enum DistrictTown {

	COLOMBO(1, "6.93548", "79.84868"), GAMPAHA(2, "7.0897", "79.9925"), KALUTARA(3, "6.5831", "79.9593"),
	KANDY(4, "7.2906", "80.6336"), MATALE(5, "7.4698", "80.6217"), NUWARA_ELIYA(6, "6.97078", "80.78286"),
	GALLE(7, "6.0461", "80.2103"), MATARA(8, "5.94851", "80.53528"), HAMBANTOTA(9, "6.1241", "81.1185"),
	JAFFNA(10, "9.66845", "80.00742"), KILINOCHCHI(11, "9.3961", "80.3982"), MANNAR(12, "8.98945", "79.87842"),
	VAVUNIYA(13, "8.7514", "80.4971"), MULLAITIVU(14, "9.268", "80.815"), BATTICALOA(15, "7.7102", "81.6924"),
	AMPARA(16, "7.29754", "81.68202"), TRINCOMALEE(17, "8.5778", "81.2289"), KURUNEGALA(18, "7.4839", "80.3683"),
	PUTTALAM(19, "8.0362", "79.8283"), ANURADHAPURA(20, "8.31223", "80.41306"), POLONNARUWA(21, "7.93965", "81.00274"),
	BADULLA(22, "6.9802", "81.0577"), MONARAGALA(23, "6.8714", "81.3487"), RATNAPURA(24, "6.6858", "80.4036"),
	KEGALLE(25, "7.2523", "80.3436");

	private final int districtId;

	private final WeatherPoint point;

	DistrictTown(int districtId, String latitude, String longitude) {
		this.districtId = districtId;
		this.point = new WeatherPoint(new BigDecimal(latitude), new BigDecimal(longitude));
	}

	public int districtId() {
		return this.districtId;
	}

	public WeatherPoint point() {
		return this.point;
	}

	public static Optional<DistrictTown> ofDistrict(int districtId) {
		return Arrays.stream(values()).filter((town) -> town.districtId == districtId).findFirst();
	}

}
