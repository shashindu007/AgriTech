package lk.agritech.connect.shared.masterdata;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One district (ATC-098). The 25 districts and their IDs are fixed (seed migration).
 */
@Schema(description = "A district of Sri Lanka.")
public record DistrictResponse(@Schema(description = "Fixed ID, 1 to 25.") short id,
		@Schema(description = "English name.") String nameEn, @Schema(description = "Sinhala name.") String nameSi,
		@Schema(description = "Tamil name. Empty until the Tamil names are checked.") String nameTa,
		@Schema(description = "Province, in English.") String province,
		@Schema(description = "False when an administrator has deactivated it: not offered in new forms, "
				+ "but old records still show it.") boolean active) {

}
