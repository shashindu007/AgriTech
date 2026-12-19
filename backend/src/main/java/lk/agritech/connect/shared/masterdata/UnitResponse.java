package lk.agritech.connect.shared.masterdata;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One unit of measure (ATC-098). Code, kind and factor are fixed: other tables store
 * amounts in these units, so changing them would change old records.
 */
@Schema(description = "A unit of measure.")
public record UnitResponse(@Schema(description = "Fixed ID.") short id,
		@Schema(description = "Fixed code, for example KG or ACRE.") String code,
		@Schema(description = "AREA, WEIGHT, VOLUME or COUNT.") String kind,
		@Schema(description = "How many base units (sq m, kg, L or piece) one of this unit is.") BigDecimal toBaseFactor,
		@Schema(description = "English name.") String nameEn, @Schema(description = "Sinhala name.") String nameSi,
		@Schema(description = "Tamil name. Empty until the Tamil names are checked.") String nameTa,
		@Schema(description = "False when an administrator has deactivated it: not offered in new forms, "
				+ "but old records still show it.") boolean active) {

}
