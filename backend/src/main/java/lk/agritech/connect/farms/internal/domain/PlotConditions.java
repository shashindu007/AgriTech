package lk.agritech.connect.farms.internal.domain;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The soil and water of a plot (ATC-014). Each one is null when the farmer did not say.
 *
 * @param soilType the kind of soil
 * @param irrigation how the plot gets its water
 * @param waterSource where the water comes from
 */
public record PlotConditions(@Schema(nullable = true) SoilType soilType, @Schema(nullable = true) Irrigation irrigation,
		@Schema(nullable = true) WaterSource waterSource) {

	/** Nothing is known. */
	public static final PlotConditions UNKNOWN = new PlotConditions(null, null, null);

}
