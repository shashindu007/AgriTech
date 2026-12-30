package lk.agritech.connect.admin.internal.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Refuses a product (ATC-084).
 *
 * @param version the version the administrator saw
 * @param reason the dealer reads it
 */
public record RejectProductRequest(@NotNull(message = "Send the version of the product.") Integer version,
		@NotBlank(message = "Write a reason. The dealer reads it.") @Size(max = 500,
				message = "Keep the reason to 500 characters or fewer.") String reason) {

}
