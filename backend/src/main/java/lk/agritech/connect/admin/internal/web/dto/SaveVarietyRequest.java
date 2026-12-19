package lk.agritech.connect.admin.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * Add or change a crop variety (ATC-098). Only the English name is required: many variety
 * names (for example "Bg 360") are the same in every language.
 */
@Schema(description = "A crop variety as the administrator enters it.")
public record SaveVarietyRequest(
		@NotBlank(message = "Enter the English name.") @Size(max = 100,
				message = "Use at most 100 characters.") String nameEn,
		@Size(max = 100, message = "Use at most 100 characters.") String nameSi,
		@Size(max = 100, message = "Use at most 100 characters.") String nameTa) {

	public TranslatedNames toNames() {
		return Names.of(this.nameEn, this.nameSi, this.nameTa);
	}

}
