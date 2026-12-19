package lk.agritech.connect.crops;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One crop of the crop list (ATC-098).
 */
@Schema(description = "A crop from the crop list.")
public record CropResponse(@Schema(description = "Crop ID.") int id,
		@Schema(description = "English name.") String nameEn, @Schema(description = "Sinhala name.") String nameSi,
		@Schema(description = "Tamil name. Empty until it is translated.") String nameTa,
		@Schema(description = "Kind of crop.") CropCategory category,
		@Schema(description = "Unit used by default for this crop, for example kg. May be empty.") Short defaultUnitId,
		@Schema(description = "False when an administrator has deactivated it: not offered in new forms, "
				+ "but old records still show it.") boolean active) {

}
