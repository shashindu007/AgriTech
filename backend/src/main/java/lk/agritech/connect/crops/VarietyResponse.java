package lk.agritech.connect.crops;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One variety of a crop (ATC-098).
 */
@Schema(description = "A variety of a crop.")
public record VarietyResponse(@Schema(description = "Variety ID.") int id,
		@Schema(description = "The crop this variety belongs to.") int cropId,
		@Schema(description = "English name.") String nameEn,
		@Schema(description = "Sinhala name. Empty when it is the same as the English name.") String nameSi,
		@Schema(description = "Tamil name. Empty until it is translated.") String nameTa,
		@Schema(description = "False when an administrator has deactivated it: not offered in new forms, "
				+ "but old records still show it.") boolean active) {

}
