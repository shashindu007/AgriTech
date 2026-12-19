package lk.agritech.connect.admin.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * New names for a district or a unit (ATC-098). Their other values are fixed.
 */
@Schema(description = "The names of a district or a unit.")
public record UpdateListNamesRequest(
		@NotBlank(message = "Enter the English name.") @Size(max = 50,
				message = "Use at most 50 characters.") String nameEn,
		@NotBlank(message = "Enter the Sinhala name.") @Size(max = 50,
				message = "Use at most 50 characters.") String nameSi,
		@Size(max = 50, message = "Use at most 50 characters.") String nameTa) {

	public TranslatedNames toNames() {
		return Names.of(this.nameEn, this.nameSi, this.nameTa);
	}

}
