package lk.agritech.connect.crops.internal.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Fertilizer a farmer used for a crop cycle (ATC-019). Everything is what the farmer
 * enters: the platform never suggests a product or an amount.
 *
 * @param productName the fertilizer type
 * @param quantity how much was used
 * @param unitId a weight or volume unit
 * @param applicationDate the day it was used, not in the future
 * @param costLkr what it cost in rupees, or empty
 */
public record RecordFertilizerRequest(
		@NotBlank(message = "Enter the fertilizer type.") @Size(max = 100,
				message = "Keep it to 100 characters or fewer.") @Pattern(regexp = "^[^\\p{Cntrl}]*$",
						message = UpdateCropCycleRequest.BAD_CHARACTER) String productName,
		@NotNull(message = "Enter the amount.") BigDecimal quantity,
		@NotNull(message = "Choose the unit.") Short unitId,
		@NotNull(message = "Enter the date.") LocalDate applicationDate, @Schema(nullable = true) BigDecimal costLkr) {

	public RecordFertilizerRequest {
		productName = (productName != null) ? productName.strip() : null;
	}

}
