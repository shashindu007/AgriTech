package lk.agritech.connect.admin.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.inputshop.VerifiedCrops;

/**
 * Approves a product (ATC-084), with the crops the administrator checked (ATC-080).
 *
 * @param version the version the administrator saw
 * @param cropIds farmers see these crops with the product; leave it out when nothing was
 * checked
 * @param cropSource where it is written; needed with crops
 */
public record ApproveProductRequest(@NotNull(message = "Send the version of the product.") Integer version,
		@Schema(nullable = true, description = "Only crops the administrator checked. Farmers see them.") @Size(
				max = 100,
				message = "Choose at most 100 crops.") List<@NotNull(
						message = "Choose a crop from the list.") Integer> cropIds,
		@Schema(nullable = true, description = "Where it is written, for example on the label. Needed with crops.",
				example = "Label of the product") @Size(max = 300,
						message = "Keep the source to 300 characters or fewer.") String cropSource) {

	/** Without crops there is no source to keep. */
	public VerifiedCrops verifiedCrops() {
		if (this.cropIds == null || this.cropIds.isEmpty()) {
			return VerifiedCrops.NONE;
		}
		boolean written = this.cropSource != null && !this.cropSource.isBlank();
		return new VerifiedCrops(this.cropIds, written ? this.cropSource.strip() : null);
	}

}
