package lk.agritech.connect.weather.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.farms.PlotPlace;
import lk.agritech.connect.weather.internal.domain.PlaceKind;

/** Which place a forecast is for (ATC-031). Never the coordinates. */
@Schema(description = "The place the forecast is really for. Show it to the user.")
public record ForecastPlace(PlaceKind kind,
		@Schema(nullable = true, description = "The plot asked for. Empty for a district or a map point.") Long plotId,
		@Schema(nullable = true) String plotName, @Schema(nullable = true,
				description = "Only for FARM_PLOT: the plot on the same farm whose place is used.") String locationPlotName) {

	public static ForecastPlace districtTown() {
		return new ForecastPlace(PlaceKind.DISTRICT_TOWN, null, null, null);
	}

	public static ForecastPlace mapPoint() {
		return new ForecastPlace(PlaceKind.MAP_POINT, null, null, null);
	}

	public static ForecastPlace of(PlotPlace plot) {
		if (plot.location() == null) {
			return new ForecastPlace(PlaceKind.DISTRICT_TOWN, plot.plotId(), plot.plotName(), null);
		}
		return plot.ownLocation() ? new ForecastPlace(PlaceKind.PLOT, plot.plotId(), plot.plotName(), null)
				: new ForecastPlace(PlaceKind.FARM_PLOT, plot.plotId(), plot.plotName(), plot.locationPlotName());
	}

}
