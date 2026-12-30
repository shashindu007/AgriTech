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
 * The changed details of a plot (ATC-010). A new plot uses {@link CreatePlotRequest},
 * with the same fields and checks plus its farm.
 *
 * @param name the plot name, unique on its farm
 * @param areaValue the area in the chosen unit, above 0, at most 3 decimals; null when
 * {@code measurements} are given
 * @param areaUnitCode an area unit code: {@code ACRE}, {@code HECTARE}, {@code PERCH} or
 * {@code SQ_M}
 * @param measurements length and width, to let the server calculate the area (ATC-012);
 * null when {@code areaValue} is given
 * @param location where the plot is, or null for no place. Leaving it out of a change
 * removes the saved place.
 * @param conditions the soil and water (ATC-014), or null when not known. Like the place,
 * leaving it out of a change removes what was saved.
 */
public record UpdatePlotRequest(
		@NotNull(message = NAME_SIZE) @Size(min = 1, max = 100, message = NAME_SIZE) @Pattern(
				regexp = SaveFarmRequest.NO_CONTROL_CHARS, message = SaveFarmRequest.BAD_CHARS) String name,
		@Schema(nullable = true) @Positive(message = AREA_NEEDED) @DecimalMax(value = MAX_AREA,
				message = AREA_TOO_LARGE) @Digits(integer = 9, fraction = 3, message = DECIMALS) BigDecimal areaValue,
		@NotBlank(message = UNIT_NEEDED) @Size(max = UNIT_MAX, message = UNIT_NEEDED) String areaUnitCode,
		@Schema(nullable = true) @Valid Measurements measurements,
		@Schema(nullable = true) @Valid SaveLocation location, @Schema(nullable = true) PlotConditions conditions) {

	static final String NAME_SIZE = "Enter a plot name with up to 100 characters.";

	public static final String AREA_NEEDED = "Enter an area above 0.";

	/** Far above any real plot in any unit; keeps the area in square metres in range. */
	public static final String MAX_AREA = "1000000";

	public static final String AREA_TOO_LARGE = "Enter an area up to 1,000,000.";

	static final String DECIMALS = "Use at most 3 decimals for the area.";

	public static final String UNIT_NEEDED = "Choose an area unit: acre, hectare, perch or square metre.";

	/** As long as a unit code can be in the database. */
	static final int UNIT_MAX = 20;

	public UpdatePlotRequest {
		name = (name != null) ? name.strip() : null;
	}

}
