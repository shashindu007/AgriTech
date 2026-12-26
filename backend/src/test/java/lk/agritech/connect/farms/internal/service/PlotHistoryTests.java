package lk.agritech.connect.farms.internal.service;

import java.math.BigDecimal;

import lk.agritech.connect.farms.PlotLocation;
import lk.agritech.connect.farms.internal.domain.AreaMethod;
import lk.agritech.connect.farms.internal.domain.Irrigation;
import lk.agritech.connect.farms.internal.domain.LengthUnit;
import lk.agritech.connect.farms.internal.domain.PlotConditions;
import lk.agritech.connect.farms.internal.domain.PlotField;
import lk.agritech.connect.farms.internal.domain.SoilType;
import lk.agritech.connect.farms.internal.domain.WaterSource;
import lk.agritech.connect.farms.internal.service.PlotHistory.Difference;
import lk.agritech.connect.farms.internal.web.dto.Measurements;
import lk.agritech.connect.farms.internal.web.dto.PlotResponse;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What the plot history (ATC-015) records for a save. Made-up plots only. */
class PlotHistoryTests {

	private static final PlotLocation HILL = PlotLocation.of(new BigDecimal("7.2917"), new BigDecimal("80.6417"));

	private static final PlotResponse PLOT = new PlotResponse(11L, 1L, "North Field", new BigDecimal("2.500"), "ACRE",
			new BigDecimal("10117.15"), AreaMethod.ENTERED, null, null, PlotConditions.UNKNOWN);

	@Test
	void aSaveWithoutAChangeRecordsNothing() {
		assertThat(PlotHistory.differences(PLOT, PLOT)).isEmpty();
	}

	@Test
	void eachChangedFieldIsOneEntryWithTheValuesBeforeAndAfter() {
		PlotResponse after = new PlotResponse(11L, 1L, "North Field 2", new BigDecimal("3"), "ACRE",
				new BigDecimal("12140.58"), AreaMethod.ENTERED, null, null,
				new PlotConditions(SoilType.LOAMY, null, WaterSource.WELL));

		assertThat(PlotHistory.differences(PLOT, after)).containsExactly(
				new Difference(PlotField.NAME, "North Field", "North Field 2"),
				new Difference(PlotField.AREA, "2.5 ACRE", "3 ACRE"),
				new Difference(PlotField.SOIL_TYPE, null, "LOAMY"),
				new Difference(PlotField.WATER_SOURCE, null, "WELL"));
	}

	@Test
	void theAreaKeepsItsUnitSoAChangeOfUnitIsClear() {
		PlotResponse after = new PlotResponse(11L, 1L, "North Field", new BigDecimal("400"), "PERCH",
				new BigDecimal("10117.15"), AreaMethod.ENTERED, null, null, PlotConditions.UNKNOWN);

		assertThat(PlotHistory.differences(PLOT, after))
			.containsExactly(new Difference(PlotField.AREA, "2.5 ACRE", "400 PERCH"));
	}

	@Test
	void anAreaFromLengthAndWidthRecordsTheMethod() {
		PlotResponse after = new PlotResponse(11L, 1L, "North Field", new BigDecimal("2.500"), "ACRE",
				new BigDecimal("10117.15"), AreaMethod.LENGTH_WIDTH,
				new Measurements(new BigDecimal("100"), new BigDecimal("101.17"), LengthUnit.METRE), null,
				PlotConditions.UNKNOWN);

		assertThat(PlotHistory.differences(PLOT, after))
			.containsExactly(new Difference(PlotField.AREA_METHOD, "ENTERED", "LENGTH_WIDTH"));
	}

	@Test
	void thePlaceIsOnlySaidToBeSavedMovedOrRemovedNeverWhere() {
		PlotResponse placed = withLocation(HILL);
		PlotResponse moved = withLocation(PlotLocation.of(new BigDecimal("7.3"), new BigDecimal("80.7")));

		assertThat(PlotHistory.differences(PLOT, placed))
			.containsExactly(new Difference(PlotField.LOCATION, null, PlotHistory.PLACE_SAVED));
		assertThat(PlotHistory.differences(placed, moved))
			.containsExactly(new Difference(PlotField.LOCATION, PlotHistory.PLACE_SAVED, PlotHistory.PLACE_SAVED));
		assertThat(PlotHistory.differences(moved, PLOT))
			.containsExactly(new Difference(PlotField.LOCATION, PlotHistory.PLACE_SAVED, null));
		assertThat(PlotHistory.differences(placed, moved).toString()).doesNotContain("7.3", "80.7", "7.29");
	}

	@Test
	void clearingTheWateringIsAChangeToNothing() {
		PlotResponse watered = withConditions(new PlotConditions(null, Irrigation.DRIP, null));

		assertThat(PlotHistory.differences(watered, PLOT))
			.containsExactly(new Difference(PlotField.IRRIGATION, "DRIP", null));
	}

	private static PlotResponse withLocation(PlotLocation location) {
		return new PlotResponse(PLOT.id(), PLOT.farmId(), PLOT.name(), PLOT.areaValue(), PLOT.areaUnitCode(),
				PLOT.areaSqM(), PLOT.areaMethod(), null, location, PLOT.conditions());
	}

	private static PlotResponse withConditions(PlotConditions conditions) {
		return new PlotResponse(PLOT.id(), PLOT.farmId(), PLOT.name(), PLOT.areaValue(), PLOT.areaUnitCode(),
				PLOT.areaSqM(), PLOT.areaMethod(), null, null, conditions);
	}

}
