package lk.agritech.connect.admin.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.crops.CropCategory;
import lk.agritech.connect.crops.CropDetails;

/**
 * Add or change a crop (ATC-098). English and Sinhala names are required in Release 1;
 * Tamil may be empty until it is translated.
 */
@Schema(description = "A crop as the administrator enters it.")
public record SaveCropRequest(
		@NotBlank(message = "Enter the English name.") @Size(max = 100,
				message = "Use at most 100 characters.") String nameEn,
		@NotBlank(message = "Enter the Sinhala name.") @Size(max = 100,
				message = "Use at most 100 characters.") String nameSi,
		@Size(max = 100, message = "Use at most 100 characters.") String nameTa,
		@NotNull(message = "Choose the kind of crop.") CropCategory category,
		@Positive(message = "Choose a unit from the list.") Short defaultUnitId) {

	public CropDetails toDetails() {
		return new CropDetails(Names.of(this.nameEn, this.nameSi, this.nameTa), this.category, this.defaultUnitId);
	}

}
