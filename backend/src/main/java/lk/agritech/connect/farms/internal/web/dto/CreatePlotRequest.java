package lk.agritech.connect.farms.internal.web.dto;

import lk.agritech.connect.farms.internal.domain.PlotConditions;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * A new plot on one of the farmer's farms (ATC-010). The same fields and checks as
 * {@link UpdatePlotRequest}, plus the farm.
 *
 * @param farmId the farm the plot is on; must be the farmer's own
 * @param name the plot name, unique on its farm
 * @param areaValue the area in the chosen unit, above 0, at most 3 decimals; null when
 * {@code measurements} are given
 * @param areaUnitCode an area unit code: {@code ACRE}, {@code HECTARE}, {@code PERCH} or
 * {@code SQ_M}
 * @param measurements length and width, to let the server calculate the area (ATC-012);
 * null when {@code areaValue} is given
 * @param location where the plot is, or null
 * @param conditions the soil and water (ATC-014), or null when not known
 */
public record CreatePlotRequest(@NotNull(message = "Choose the farm of the plot.") Long farmId,
		@NotNull(message = UpdatePlotRequest.NAME_SIZE) @Size(min = 1, max = 100,
				message = UpdatePlotRequest.NAME_SIZE) @Pattern(regexp = SaveFarmRequest.NO_CONTROL_CHARS,
						message = SaveFarmRequest.BAD_CHARS) String name,
		@Schema(nullable = true) @Positive(message = UpdatePlotRequest.AREA_NEEDED) @DecimalMax(
				value = UpdatePlotRequest.MAX_AREA, message = UpdatePlotRequest.AREA_TOO_LARGE) @Digits(integer = 9,
						fraction = 3, message = UpdatePlotRequest.DECIMALS) BigDecimal areaValue,
		@NotBlank(message = UpdatePlotRequest.UNIT_NEEDED) @Size(max = UpdatePlotRequest.UNIT_MAX,
				message = UpdatePlotRequest.UNIT_NEEDED) String areaUnitCode,
		@Schema(nullable = true) @Valid Measurements measurements,
		@Schema(nullable = true) @Valid SaveLocation location, @Schema(nullable = true) PlotConditions conditions) {

	public CreatePlotRequest {
		name = (name != null) ? name.strip() : null;
	}

	/** The plot details without the farm, checked the same way. */
	public UpdatePlotRequest details() {
		return new UpdatePlotRequest(this.name, this.areaValue, this.areaUnitCode, this.measurements, this.location,
				this.conditions);
	}

}
